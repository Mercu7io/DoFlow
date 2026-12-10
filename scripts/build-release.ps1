<#
.SYNOPSIS
    Builds Android release (APK + AAB) and Windows installers (MSIX + EXE + MSI) in one step.
#>
param(
    [string]$Version = "",
    [switch]$SkipVersionBump
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path "$PSScriptRoot\.."

if (-not $env:JAVA_HOME) {
    $detectedJdk = Get-ChildItem "$env:USERPROFILE\.gradle\jdks" -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -like "*-21-*" } |
        Select-Object -First 1 -ExpandProperty FullName
    if ($detectedJdk) { $env:JAVA_HOME = $detectedJdk }
}

$versionPropsPath = Join-Path $RepoRoot "version.properties"
if ([string]::IsNullOrWhiteSpace($Version) -and (Test-Path $versionPropsPath)) {
    $line = Get-Content $versionPropsPath | Where-Object { $_ -match '^versionName=' } | Select-Object -First 1
    if ($line) { $Version = ($line -split '=', 2)[1].Trim() }
}
if ([string]::IsNullOrWhiteSpace($Version)) { $Version = "1.0.0" }

$gradleArgs = @(":androidApp:assembleRelease", ":androidApp:bundleRelease", ":desktopApp:packageExe", ":desktopApp:packageMsi", "--no-daemon")
if ($SkipVersionBump) { $gradleArgs += "-PskipVersionBump" }

Push-Location $RepoRoot
try {
    Write-Host "1. Building Android APK/AAB and Windows EXE/MSI..."
    & "$RepoRoot\gradlew.bat" @gradleArgs
    if ($LASTEXITCODE -ne 0) { throw "Gradle release build failed" }

    Write-Host "2. Building Windows MSIX ($Version)..."
    & powershell -ExecutionPolicy Bypass -File "$RepoRoot\desktopApp\packaging\msix\build-msix.ps1" -Version $Version
    if ($LASTEXITCODE -ne 0) { throw "MSIX packaging failed" }
} finally {
    Pop-Location
}

Write-Host ""
Write-Host "Release artifacts ready:"
Write-Host "  Android APK : $RepoRoot\androidApp\build\outputs\apk\release\androidApp-release.apk"
Write-Host "  Android AAB : $RepoRoot\androidApp\build\outputs\bundle\release\androidApp-release.aab"
Write-Host "  Windows MSIX: $RepoRoot\desktopApp\packaging\msix\out\DoFlow-$Version-x64.msix"
Write-Host "  Windows EXE : $RepoRoot\desktopApp\build\compose\binaries\main\exe\"
Write-Host "  Windows MSI : $RepoRoot\desktopApp\build\compose\binaries\main\msi\"
