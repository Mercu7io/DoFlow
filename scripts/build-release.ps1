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

$gradleArgs = @(":androidApp:assembleRelease", ":androidApp:bundleRelease", ":wearApp:assembleRelease", ":wearApp:bundleRelease", ":desktopApp:packageExe", ":desktopApp:packageMsi", "--no-daemon")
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
$rootLinks = @(
    @{ Src = "$RepoRoot\androidApp\build\outputs\apk\release\androidApp-release.apk"; Dst = "$RepoRoot\DoFlow.apk" },
    @{ Src = "$RepoRoot\androidApp\build\outputs\bundle\release\androidApp-release.aab"; Dst = "$RepoRoot\DoFlow.aab" },
    @{ Src = "$RepoRoot\wearApp\build\outputs\apk\release\wearApp-release.apk"; Dst = "$RepoRoot\DoFlow-Wear.apk" },
    @{ Src = "$RepoRoot\wearApp\build\outputs\bundle\release\wearApp-release.aab"; Dst = "$RepoRoot\DoFlow-Wear.aab" },
    @{ Src = (Get-ChildItem "$RepoRoot\desktopApp\build\compose\binaries\main\msi\*.msi" -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName); Dst = "$RepoRoot\DoFlow.msi" },
    @{ Src = (Get-ChildItem "$RepoRoot\desktopApp\build\compose\binaries\main\exe\*.exe" -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName); Dst = "$RepoRoot\DoFlow.exe" },
    @{ Src = "$RepoRoot\desktopApp\packaging\msix\out\DoFlow-$Version-x64.msix"; Dst = "$RepoRoot\DoFlow.msix" }
)
foreach ($link in $rootLinks) {
    if ($link.Src -and (Test-Path $link.Src)) {
        Remove-Item $link.Dst -Force -ErrorAction SilentlyContinue
        try { New-Item -ItemType HardLink -Path $link.Dst -Target $link.Src | Out-Null } catch { Copy-Item $link.Src -Destination $link.Dst -Force }
    }
}

Write-Host "Release artifacts ready (and linked at repo root):"
Write-Host "  Android APK : $RepoRoot\DoFlow.apk"
Write-Host "  Android AAB : $RepoRoot\DoFlow.aab"
Write-Host "  Wear OS APK : $RepoRoot\DoFlow-Wear.apk"
Write-Host "  Wear OS AAB : $RepoRoot\DoFlow-Wear.aab"
Write-Host "  Windows MSIX: $RepoRoot\DoFlow.msix"
Write-Host "  Windows EXE : $RepoRoot\DoFlow.exe"
Write-Host "  Windows MSI : $RepoRoot\DoFlow.msi"
