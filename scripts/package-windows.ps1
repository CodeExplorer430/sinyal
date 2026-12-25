<#
 Builds a self-contained Sinyal app image (and an MSI with -Installer) with jlink + jpackage.
   powershell -ExecutionPolicy Bypass -File scripts\package-windows.ps1 [-Installer] [-SkipBuild] [-Print]
 -Print shows the plan and changes nothing.
 STATUS: written, NOT VERIFIED. It was never run on Windows. An MSI needs WiX Toolset 3.x on PATH (jpackage requirement).
 Needs a JDK 17.0.21 or later in JAVA_HOME. Not done on purpose: code signing, auto-update.
#>
param([switch]$Installer, [switch]$SkipBuild, [switch]$Print)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to a JDK 17.0.21 or later.' }
$jdk = $env:JAVA_HOME
# jdk.crypto.ec is needed for elliptic-curve TLS and jlink does not find it by itself (see package-unix.sh).
$modules = 'sinyal,jdk.crypto.ec'
$pom = Get-Content -Raw (Join-Path $root 'pom.xml')
. (Join-Path $PSScriptRoot 'lane.ps1')
$jarVersion = Get-SinyalVersion $pom
$version = $jarVersion -replace '-SNAPSHOT$', ''   # jpackage takes numbers only
Assert-PatchedJdk17
Assert-MaintainedWrapper (Join-Path $root '.mvn/wrapper/maven-wrapper.properties')
$mvnw = Join-Path $root 'mvnw.cmd'
$repo = Join-Path $root '.mvn/repository-c'
$jfx = [regex]::Match($pom, '<javafx.version>(.*?)</javafx.version>').Groups[1].Value
$gson = [regex]::Match($pom, '<gson.version>(.*?)</gson.version>').Groups[1].Value
$slf4j = [regex]::Match($pom, '<slf4j.version>(.*?)</slf4j.version>').Groups[1].Value
$logback = [regex]::Match($pom, '<logback.version>(.*?)</logback.version>').Groups[1].Value
# Windows recognizes an upgrade of Sinyal by this code. It must NEVER change, or a new version installs beside the old one.
$upgradeCode = '20e81c69-f023-4561-902f-547d803df197'
$msiArgs = @('--description', 'Cross-platform JavaFX SMS client with an offline simulator',
  '--copyright', 'Copyright (c) 2026 Miguel Harvey N. Velasco', '--license-file', (Join-Path $root 'LICENSE'),
  '--win-upgrade-uuid', $upgradeCode, '--win-menu', '--win-shortcut', '--win-dir-chooser')
$mvnArgs = @('-B', '-ntp', '-Pmaintained', "-Dmaven.repo.local=$repo", 'clean', 'package', '-DskipTests')
if ($Print) {   # planning still checks the JDK and the wrapper pin above
  Write-Output "JavaFX $jfx, Gson $gson, SLF4J $slf4j, Logback $logback, app version $version, jar sinyal-$jarVersion.jar"
  if (-not $SkipBuild) { Write-Output "build: $mvnw $($mvnArgs -join ' ')" }
  Write-Output "jlink modules: $modules"
  Write-Output "repository: $repo"
  if ($Installer) { Write-Output "MSI options: $($msiArgs -join ' ')" }
  Write-Output "output:$(Join-Path $root 'target/package')$(if ($Installer) { ' (app image and MSI)' } else { ' (app image)' })"
  return
}
Assert-RunningMaven $mvnw
if (-not $SkipBuild) {
  Push-Location $root
  try { & $mvnw @mvnArgs; if ($LASTEXITCODE -ne 0) { throw 'Maven build failed' } } finally { Pop-Location }
}
$jar = Join-Path $root "target\sinyal-$jarVersion.jar"
Assert-JarLane $jar (-not $SkipBuild)
$out = Join-Path $root 'target\package'
$mods = Join-Path $out 'mods'
if (Test-Path $mods) { Remove-Item -Recurse -Force $mods }       # owned by this script, recreated below
if (Test-Path "$out\runtime") { Remove-Item -Recurse -Force "$out\runtime" }
if (Test-Path "$out\app") { Remove-Item -Recurse -Force "$out\app" }
New-Item -ItemType Directory -Force $mods | Out-Null
Copy-Item $jar $mods
foreach ($m in 'base','graphics','controls','fxml') {
  $jar = Join-Path $repo "org\openjfx\javafx-$m\$jfx\javafx-$m-$jfx-win.jar"
  if (-not (Test-Path $jar)) { throw "Missing $jar" }
  Copy-Item $jar $mods
}
Copy-Item (Join-Path $repo "com\google\code\gson\gson\$gson\gson-$gson.jar") $mods
Copy-Item (Join-Path $repo "org\slf4j\slf4j-api\$slf4j\slf4j-api-$slf4j.jar") $mods
foreach ($m in 'classic','core') { Copy-Item (Join-Path $repo "ch\qos\logback\logback-$m\$logback\logback-$m-$logback.jar") $mods }
& "$jdk\bin\jlink.exe" --module-path "$jdk\jmods;$mods" --add-modules $modules --output "$out\runtime" --strip-debug --no-header-files --no-man-pages --compress=2
if ($LASTEXITCODE -ne 0) { throw "jlink failed ($LASTEXITCODE)" }
# jlink copies only the JDK's own license texts, and most of the jars carry none.
Copy-Item -Recurse (Join-Path $root 'packaging\legal\*') "$out\runtime\legal"
New-Item -ItemType Directory -Force "$out\runtime\legal\sinyal" | Out-Null
Copy-Item (Join-Path $root 'LICENSE') "$out\runtime\legal\sinyal"
# JavaFX natives live inside the Maven jars; jlink does not copy them, so extract the DLLs next to the runtime's own.
Add-Type -AssemblyName System.IO.Compression.FileSystem
foreach ($jar in Get-ChildItem $mods -Filter 'javafx-*.jar') {
  $zip = [IO.Compression.ZipFile]::OpenRead($jar.FullName)
  foreach ($e in $zip.Entries | Where-Object { $_.Name -like '*.dll' }) {
    [IO.Compression.ZipFileExtensions]::ExtractToFile($e, (Join-Path "$out\runtime\bin" $e.Name), $true)
  }
  $zip.Dispose()
}
& "$jdk\bin\jpackage.exe" --type app-image --name Sinyal --app-version $version --dest "$out\app" `
  --module sinyal/io.github.codeexplorer430.sinyal.app.SinyalApp --module-path $mods --runtime-image "$out\runtime" `
  --icon (Join-Path $root 'packaging\icons\sinyal.ico') --vendor 'Miguel Harvey N. Velasco'
if ($LASTEXITCODE -ne 0) { throw "jpackage failed ($LASTEXITCODE)" }
Write-Host "app image: $out\app\Sinyal"
if ($Installer) {
  & "$jdk\bin\jpackage.exe" --type msi --name Sinyal --app-version $version --dest "$out\installer" --app-image "$out\app\Sinyal" `
    --vendor 'Miguel Harvey N. Velasco' @msiArgs
  if ($LASTEXITCODE -ne 0) { throw "jpackage failed for the MSI ($LASTEXITCODE)" }
  Write-Host "installer: $out\installer"
}
