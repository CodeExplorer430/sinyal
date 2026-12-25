# Dot-sourced by the PowerShell scripts: the same lane checks as lane.sh. NOT VERIFIED on Windows (exercised with pwsh on Linux).
function Get-JdkVersion {
  $release = Join-Path $env:JAVA_HOME 'release'
  if (Test-Path $release) { [regex]::Match((Get-Content -Raw $release), 'JAVA_VERSION="([^"]+)"').Groups[1].Value } else { '' }
}
function Assert-PatchedJdk17 {
  $found = Get-JdkVersion
  if ($found -notmatch '^17\.0\.(\d+)' -or [int]$Matches[1] -lt 21) {
    throw "Sinyal needs a patched JDK 17 (17.0.21 or later); JAVA_HOME has '$found'."
  }
}
function Assert-MaintainedWrapper([string]$props) {
  $text = Get-Content -Raw $props
  if ($text -notmatch 'distributionUrl=.*apache-maven-3\.10\.3-bin\.zip' -or $text -notmatch 'distributionSha256Sum=[0-9a-f]{64}') {
    throw 'The Maven wrapper is not pinned to Maven 3.10.3 with a SHA-256.'
  }
  $env:MAVEN_USER_HOME = Join-Path $root '.tools/maven-user-home-c'   # as in lane.sh: this Maven stays inside the project
  New-Item -ItemType Directory -Force $env:MAVEN_USER_HOME | Out-Null
}
# Asks the wrapper which Maven and Java it really runs, and refuses anything but the pinned Maven on the Java in JAVA_HOME.
function Assert-RunningMaven([string]$mvnw) {
  Push-Location $root
  try { $said = (& $mvnw -B -ntp -v) -join "`n"; if ($LASTEXITCODE -ne 0) { throw "The Maven wrapper did not start ($LASTEXITCODE)." } } finally { Pop-Location }
  if ($said -notmatch '(?m)^Apache Maven 3\.10\.3 ') { throw "Sinyal needs Maven 3.10.3, but the wrapper runs: $said" }
  if ($said -notmatch "(?m)^Java version: $([regex]::Escape((Get-JdkVersion))),") { throw "Maven does not run on the Java in JAVA_HOME: $said" }
}
# The version of Sinyal itself in the text of pom.xml; the jar in target/ is named after it.
function Get-SinyalVersion([string]$pom) {
  $found = [regex]::Match($pom, '<artifactId>sinyal</artifactId>\s*<version>(.*?)</version>').Groups[1].Value
  if (-not $found) { throw 'No version of Sinyal found in pom.xml.' }
  $found
}
# Refuses a missing jar, a jar of another build, with the wrong live capability (ADR 0014), or older than the sources.
function Assert-JarLane([string]$jar, [bool]$justBuilt) {
  if (-not (Test-Path -LiteralPath $jar)) { throw "No ${jar}: build first." }
  Add-Type -AssemblyName System.IO.Compression.FileSystem
  $zip = [IO.Compression.ZipFile]::OpenRead($jar)
  try {
    $entry = $zip.GetEntry('io/github/codeexplorer430/sinyal/build.properties')
    if (-not $entry) { throw "$jar has no build.properties" }
    $reader = New-Object IO.StreamReader($entry.Open())
    $text = $reader.ReadToEnd(); $reader.Dispose()
  } finally { $zip.Dispose() }
  if ($text -notmatch '(?m)^lane=maintained\r?$' -or $text -notmatch '(?m)^live=true\r?$') {
    throw "$jar was not built with the maintained profile; build again without -SkipBuild."
  }
  if (-not $justBuilt) {
    $built = (Get-Item $jar).LastWriteTimeUtc
    $sources = @(Get-ChildItem -Recurse -File (Join-Path $root 'src/main')) + (Get-Item (Join-Path $root 'pom.xml'))
    if ($sources | Where-Object { $_.LastWriteTimeUtc -gt $built }) { throw "$jar is older than the sources; build again without -SkipBuild." }
  }
}
