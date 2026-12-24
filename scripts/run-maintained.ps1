# Runs Sinyal on lane C with a plain `java --module-path ... --module sinyal/<main class>` command (no javafx:run).
#   .\scripts\run-maintained.ps1 [-SkipBuild] [-Offline] [-Print] [-DataDir DIR]
# Windows: written to mirror run-maintained.sh. NOT VERIFIED on Windows (only a PowerShell parse and dry run on Linux).
# Needs JAVA_HOME set to a JDK 17 (a recent 17.0.x is recommended) and Maven's download access on first run.
param([switch]$SkipBuild, [switch]$Offline, [switch]$Print, [string]$DataDir)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to a JDK 17.' }
$java = Join-Path $env:JAVA_HOME 'bin/java'
. (Join-Path $PSScriptRoot 'lane.ps1')
Assert-PatchedJdk17
$jvm = @()
if ($PSBoundParameters.ContainsKey('DataDir')) {
  if (-not $DataDir -or $DataDir.StartsWith('-')) { throw '-DataDir needs a folder.' }
  if (Test-Path -LiteralPath $DataDir -PathType Leaf) { throw "-DataDir: $DataDir exists and is not a folder." }
  $jvm += '-Dsinyal.data.dir=' + $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($DataDir)
}
$props = Join-Path $root 'maintained/.mvn/wrapper/maven-wrapper.properties'
Assert-MaintainedWrapper $props
$mvnwName = if ($env:OS -eq 'Windows_NT') { 'maintained/mvnw.cmd' } else { 'maintained/mvnw' }
$mvnw = Join-Path $root $mvnwName
$pom = Get-Content -Raw (Join-Path $root 'pom.xml')
$mod = [regex]::Match($pom, '<main.module>(.*?)</main.module>').Groups[1].Value
$cls = [regex]::Match($pom, '<main.class>(.*?)</main.class>').Groups[1].Value
if (-not $mod -or -not $cls) { throw 'main.module/main.class not found in pom.xml' }
$out = Join-Path $root 'target/run'
New-Item -ItemType Directory -Force $out | Out-Null
$repo = Join-Path $root '.mvn/repository-c'
if (-not $SkipBuild) {
  $mvnArgs = @('-B', '-ntp', '-q')
  if ($Offline) { $mvnArgs += '-o' }
  $mvnArgs += @('-Pmaintained', "-Dmaven.repo.local=$repo", '-Dmaven.test.skip=true', 'package', 'dependency:build-classpath',
    "-Dmdep.outputFile=$(Join-Path $out 'modulepath.txt')", '-DincludeScope=runtime')
  Push-Location $root
  try { & $mvnw @mvnArgs; if ($LASTEXITCODE -ne 0) { throw "Maven failed ($LASTEXITCODE)" } } finally { Pop-Location }
}
$modPathFile = Join-Path $out 'modulepath.txt'
if (-not (Test-Path $modPathFile)) { throw 'No module path yet: run without -SkipBuild first.' }
$jar = (Get-ChildItem (Join-Path $root 'target') -Filter 'sinyal-*-SNAPSHOT.jar' | Select-Object -First 1).FullName
Assert-JarLane $jar 'maintained' (-not $SkipBuild)
$sep = [System.IO.Path]::PathSeparator
# Maven lists each OpenJFX module twice (plain jar and platform jar); the first on a module path wins, so keep the platform jar.
$entries = (Get-Content -Raw $modPathFile).Trim().Split($sep) | Where-Object {
  $e = $_
  -not ($e -match 'javafx-[a-z]+-[0-9.]+\.jar$' -and (@('linux', 'win', 'mac', 'mac-aarch64') | Where-Object { Test-Path ($e -replace '\.jar$', "-$_.jar") }))
}
$modulePath = (@($jar) + $entries) -join $sep
$javaArgs = $jvm + @('--module-path', $modulePath, '--module', "$mod/$cls")
if ($Print) { Write-Output ($java + ' ' + ($javaArgs | ForEach-Object { '"' + $_ + '"' }) -join ' '); return }
& $java @javaArgs
