<#
 Builds a self-contained Sinyal app image (and an MSI with -Installer) with jlink + jpackage.
   powershell -ExecutionPolicy Bypass -File scripts\package-windows.ps1 [-Installer] [-SkipBuild] [-Lane maintained|historical] [-Print]
 -Lane maintained (default) or historical (simulation-only replay build, ADR 0014). -Print shows the plan and changes nothing.
 STATUS: written, NOT VERIFIED. It was never run on Windows. An MSI needs WiX Toolset 3.x on PATH (jpackage requirement).
 Needs JDK 17 in JAVA_HOME. Not done on purpose: code signing, auto-update.
#>
param([switch]$Installer, [switch]$SkipBuild, [switch]$Print, [ValidateSet('maintained', 'historical')][string]$Lane = 'maintained')
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to a JDK 17.' }
$jdk = $env:JAVA_HOME
# jdk.crypto.ec is needed for elliptic-curve TLS and jlink does not find it by itself (see package-unix.sh).
$modules = 'sinyal,jdk.crypto.ec'
$pom = Get-Content -Raw (Join-Path $root 'pom.xml')
$version = [regex]::Match($pom, '<version>(.*?)-SNAPSHOT</version>').Groups[1].Value
. (Join-Path $PSScriptRoot 'lane.ps1')
$profileArgs = @()
$mvnw = Join-Path $root 'mvnw.cmd'
$repo = Join-Path $root '.mvn/repository'
$section = $pom
if ($Lane -eq 'maintained') {
  Assert-PatchedJdk17
  Assert-MaintainedWrapper (Join-Path $root 'maintained/.mvn/wrapper/maven-wrapper.properties')
  $profileArgs = @('-Pmaintained')
  $mvnw = Join-Path $root 'maintained/mvnw.cmd'
  $repo = Join-Path $root '.mvn/repository-c'
  $section = $pom.Substring($pom.IndexOf('<id>maintained</id>'))
}
$jfx = [regex]::Match($section, '<javafx.version>(.*?)</javafx.version>').Groups[1].Value
$gson = [regex]::Match($section, '<gson.version>(.*?)</gson.version>').Groups[1].Value
$mvnArgs = @('-B', '-ntp') + $profileArgs + @("-Dmaven.repo.local=$repo", 'clean', 'package', '-DskipTests')
if ($Print) {   # planning still checks the JDK and the wrapper pin above
  Write-Output "lane: $Lane, JavaFX $jfx, Gson $gson, app version $version"
  if (-not $SkipBuild) { Write-Output "build: $mvnw $($mvnArgs -join ' ')" }
  Write-Output "jlink modules: $modules"
  Write-Output "repository: $repo"
  Write-Output "output: $(Join-Path $root 'target/package')$(if ($Installer) { ' (app image and MSI)' } else { ' (app image)' })"
  return
}
if (-not $SkipBuild) {
  Push-Location $root
  try { & $mvnw @mvnArgs; if ($LASTEXITCODE -ne 0) { throw 'Maven build failed' } } finally { Pop-Location }
}
$jar = (Get-ChildItem (Join-Path $root 'target') -Filter 'sinyal-*-SNAPSHOT.jar' | Select-Object -First 1).FullName
Assert-JarLane $jar $Lane (-not $SkipBuild)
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
& "$jdk\bin\jlink.exe" --module-path "$jdk\jmods;$mods" --add-modules $modules --output "$out\runtime" --strip-debug --no-header-files --no-man-pages --compress=2
if ($LASTEXITCODE -ne 0) { throw "jlink failed ($LASTEXITCODE)" }
# The OpenJFX and Gson jars carry no license text, and jlink copies only the JDK's own.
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
    --vendor 'Miguel Harvey N. Velasco' --win-menu --win-shortcut --win-dir-chooser
  if ($LASTEXITCODE -ne 0) { throw "jpackage failed for the MSI ($LASTEXITCODE)" }
  Write-Host "installer: $out\installer"
}
