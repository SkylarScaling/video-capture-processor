<#
.SYNOPSIS
Builds the app and packages it as a Windows application folder with its own Java runtime.

.DESCRIPTION
Runs "mvn clean package" (including the tests), then jpackage. The result is
<Destination>\VideoCaptureProcessor\VideoCaptureProcessor.exe.

The app keeps its settings, games, icons, clip marks and logs in that same folder, so
running the script again replaces only the .exe, "app" and "runtime" and leaves
everything else alone.

.PARAMETER Destination
The folder to create the application folder in. Defaults to "dist" in the project.

.PARAMETER JavaHome
The JDK to build with (25 or newer). Without it the script uses the newest one it finds
in JAVA_HOME, on the PATH and in the usual install folders.

.PARAMETER SkipTests
Package without running the tests.

.EXAMPLE
.\package.ps1 -Destination D:\Apps -JavaHome C:\Installs\jdk-27.0.1.1
#>
[CmdletBinding()]
param(
    [string]$Destination,
    [string]$JavaHome,
    [switch]$SkipTests
)

$ErrorActionPreference = 'Stop'

$name = 'VideoCaptureProcessor'
$module = 'com.wheezy.apps.vidcapproc/com.wheezy.apps.vidcapproc.VideoCaptureProcessor'

if (-not $Destination) { $Destination = Join-Path $PSScriptRoot 'dist' }
# A relative path means relative to where the caller is, not to the process's directory
$Destination = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Destination)
$appFolder = Join-Path $Destination $name
$exe = Join-Path $appFolder "$name.exe"

function Assert-NotRunning {
    $running = Get-Process -Name $name -ErrorAction SilentlyContinue | Where-Object { $_.Path -eq $exe }
    if ($running) { throw "$exe is running. Close it and run this script again." }
}

# The version of the JDK in a folder, or nothing if it is not a JDK 25 or newer with jpackage
function Get-JdkVersion([string]$folder) {
    if (-not $folder) { return }
    $release = Join-Path $folder 'release'
    if (-not (Test-Path (Join-Path $folder 'bin\jpackage.exe')) -or -not (Test-Path $release)) { return }
    $line = Select-String -Path $release -Pattern '^JAVA_VERSION="(\d+(\.\d+){0,3})' | Select-Object -First 1
    if (-not $line) { return }
    $text = $line.Matches[0].Groups[1].Value
    if ($text -notmatch '\.') { $text = "$text.0" }
    $version = [version]$text
    if ($version.Major -ge 25) { $version }
}

function Find-Jdk {
    $candidates = @($env:JAVA_HOME)
    $onPath = Get-Command jpackage.exe -ErrorAction SilentlyContinue
    if ($onPath) { $candidates += Split-Path (Split-Path $onPath.Source) }
    foreach ($parent in "$env:ProgramFiles\Java", "$env:ProgramFiles\Eclipse Adoptium",
            "$env:ProgramFiles\Microsoft", 'C:\Installs') {
        if (Test-Path $parent) { $candidates += Get-ChildItem -Directory $parent | ForEach-Object FullName }
    }
    $candidates | Where-Object { Get-JdkVersion $_ } |
        Sort-Object { Get-JdkVersion $_ } -Descending | Select-Object -First 1
}

# Check everything that can be checked before the slow build
if (-not $JavaHome) {
    $JavaHome = Find-Jdk
    if (-not $JavaHome) { throw 'No JDK 25 or newer was found. Install one, or pass -JavaHome with its folder.' }
    Write-Host "Using the JDK in $JavaHome"
}
elseif (-not (Get-JdkVersion $JavaHome)) {
    throw "$JavaHome is not a JDK 25 or newer with jpackage."
}
$jpackage = Join-Path $JavaHome 'bin\jpackage.exe'
if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) { throw 'Maven (mvn) was not found on the PATH.' }

# Never replace files in a folder this script did not make
if ((Test-Path $appFolder) -and -not (Test-Path $exe) -and (Get-ChildItem -Force $appFolder)) {
    throw "$appFolder already exists and holds something other than a packaged app. Choose another -Destination."
}
Assert-NotRunning

$staging = Join-Path ([IO.Path]::GetTempPath()) ("vcp-package-" + [guid]::NewGuid())
$oldJavaHome = $env:JAVA_HOME
Push-Location $PSScriptRoot
try {
    $env:JAVA_HOME = $JavaHome

    $mavenArguments = @('clean', 'package')
    if ($SkipTests) { $mavenArguments += '-DskipTests' }
    & mvn @mavenArguments
    if ($LASTEXITCODE -ne 0) { throw "The Maven build failed (exit code $LASTEXITCODE)." }

    $jar = @(Get-ChildItem 'target\video-capture-processor-*.jar')
    if ($jar.Count -ne 1) { throw "Expected one application jar in target, found $($jar.Count)." }

    # jaxb.runtime is only found as a service, so it has to be added by name.
    # The picture decoders are not full modules, so jpackage cannot build them into the
    # runtime: as its input they are copied into "app" and put on the class path.
    & $jpackage --type app-image --name $name --dest $staging `
        --input (Join-Path $PSScriptRoot 'target\decoders') `
        --module-path "$($jar[0].FullName);$(Join-Path $PSScriptRoot 'target\modules')" `
        --module $module `
        --add-modules org.glassfish.jaxb.runtime `
        --icon (Join-Path $PSScriptRoot 'packaging\VideoCaptureProcessor.ico') `
        --java-options '--enable-native-access=javafx.graphics'
    if ($LASTEXITCODE -ne 0) { throw "jpackage failed (exit code $LASTEXITCODE)." }

    # The app may have been started while the build ran
    Assert-NotRunning
    New-Item -ItemType Directory -Force $appFolder | Out-Null
    foreach ($item in 'app', 'runtime', "$name.exe", "$name.ico") {
        $source = Join-Path $staging "$name\$item"
        if (-not (Test-Path $source)) { continue }
        $target = Join-Path $appFolder $item
        # jpackage marks some files read-only, which -Force gets past
        if (Test-Path $target) { Remove-Item -Recurse -Force $target }
        Copy-Item -Recurse -Force $source $target
    }
    # The licenses of what the app is built from travel with it
    Copy-Item -Force (Join-Path $PSScriptRoot 'THIRD-PARTY-NOTICES.txt') $appFolder
}
finally {
    $env:JAVA_HOME = $oldJavaHome
    Pop-Location
    if (Test-Path $staging) { Remove-Item -Recurse -Force $staging }
}

Write-Host "Packaged app: $exe"
