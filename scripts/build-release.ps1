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
$versionCode = 1
if (Test-Path $versionPropsPath) {
    $codeLine = Get-Content $versionPropsPath | Where-Object { $_ -match '^versionCode=' } | Select-Object -First 1
    if ($codeLine) {
        $parsedCode = 0
        if ([int]::TryParse(($codeLine -split '=', 2)[1].Trim(), [ref]$parsedCode)) {
            $versionCode = $parsedCode
        }
    }
    if ([string]::IsNullOrWhiteSpace($Version)) {
        $nameLine = Get-Content $versionPropsPath | Where-Object { $_ -match '^versionName=' } | Select-Object -First 1
        if ($nameLine) { $Version = ($nameLine -split '=', 2)[1].Trim() }
    }
}
if ([string]::IsNullOrWhiteSpace($Version)) { $Version = "1.0.0" }

function Get-VersionUsageReasons {
    param([string]$Ver)
    $reasons = @()

    $msixPath = Join-Path $RepoRoot "desktopApp\packaging\msix\out\DoFlow-$Ver-x64.msix"
    if (Test-Path $msixPath) {
        $reasons += "MSIX local existant ($msixPath)"
    }

    $msiMatch = Get-ChildItem (Join-Path $RepoRoot "desktopApp\build\compose\binaries\main\msi") -Filter "*$Ver*.msi" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($msiMatch) {
        $reasons += "MSI local existant ($($msiMatch.Name))"
    }

    $exeMatch = Get-ChildItem (Join-Path $RepoRoot "desktopApp\build\compose\binaries\main\exe") -Filter "*$Ver*.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($exeMatch) {
        $reasons += "EXE local existant ($($exeMatch.Name))"
    }

    if (Get-Command git -ErrorAction SilentlyContinue) {
        Push-Location $RepoRoot
        try {
            $localTag = & git tag --list "v$Ver" 2>$null
            if ($LASTEXITCODE -eq 0 -and -not [string]::IsNullOrWhiteSpace($localTag)) {
                $reasons += "Tag Git local v$Ver"
            }
            $remoteTag = & git ls-remote --tags origin "refs/tags/v$Ver" 2>$null
            if ($LASTEXITCODE -eq 0 -and -not [string]::IsNullOrWhiteSpace($remoteTag)) {
                $reasons += "Tag Git distant v$Ver (origin)"
            }
        } catch {
            # Ignore offline/git lookup issues
        } finally {
            Pop-Location
        }
    }

    return $reasons
}

function Step-PatchVersion {
    param([string]$Ver)
    if ($Ver -match '^(\d+)\.(\d+)\.(\d+)(.*)$') {
        $major = [int]$Matches[1]
        $minor = [int]$Matches[2]
        $patch = [int]$Matches[3] + 1
        $suffix = $Matches[4]
        return "$major.$minor.$patch$suffix"
    }
    if ($Ver -match '^(\d+)\.(\d+)$') {
        return "$($Matches[1]).$($Matches[2]).1"
    }
    return "$Ver.1"
}

function Save-VersionProperties {
    param(
        [string]$Path,
        [int]$Code,
        [string]$Name
    )
    $timestamp = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
    $content = @(
        "#Updated by scripts/build-release.ps1 ($timestamp)"
        "versionCode=$Code"
        "versionName=$Name"
    )
    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllLines($Path, $content, $utf8NoBom)
}

$effectiveSkipVersionBump = [bool]$SkipVersionBump
$usageReasons = @(Get-VersionUsageReasons -Ver $Version)
if ($usageReasons.Count -gt 0) {
    Write-Host ""
    Write-Host "ATTENTION: La version '$Version' semble deja utilisee :" -ForegroundColor Yellow
    foreach ($r in $usageReasons) {
        Write-Host "  - $r" -ForegroundColor Yellow
    }
    Write-Host ""
    Write-Host "Que voulez-vous faire ?"
    Write-Host "  1 - Incrementer la version automatiquement"
    Write-Host "  2 - Forcer la compilation avec la meme version ($Version)"

    $choice = ""
    while ($choice -ne "1" -and $choice -ne "2") {
        $choice = (Read-Host "Votre choix (1 ou 2)").Trim()
    }

    if ($choice -eq "1") {
        $nextVersion = Step-PatchVersion -Ver $Version
        while ((@(Get-VersionUsageReasons -Ver $nextVersion)).Count -gt 0) {
            $nextVersion = Step-PatchVersion -Ver $nextVersion
        }
        $versionCode += 1
        $Version = $nextVersion
        Save-VersionProperties -Path $versionPropsPath -Code $versionCode -Name $Version
        $effectiveSkipVersionBump = $true
        Write-Host "Version incrementee -> versionName=$Version, versionCode=$versionCode (version.properties mis a jour)." -ForegroundColor Green
    } else {
        $effectiveSkipVersionBump = $true
        Write-Host "Compilation forcee avec la version $Version (versionCode=$versionCode inchange)." -ForegroundColor Cyan
    }
}

$env:DOFLOW_VERSION_NAME = $Version
$env:DOFLOW_VERSION_CODE = "$versionCode"

$gradleArgs = @(
    ":androidApp:assembleRelease",
    ":androidApp:bundleRelease",
    ":wearApp:assembleRelease",
    ":wearApp:bundleRelease",
    ":desktopApp:packageExe",
    ":desktopApp:packageMsi",
    ":desktopApp:createDistributable",
    "--no-daemon",
    "-Dkotlin.compiler.execution.strategy=in-process"
)
if ($effectiveSkipVersionBump) { $gradleArgs += "-PskipVersionBump" }

Push-Location $RepoRoot
try {
    Write-Host "1. Building Android APK/AAB and Windows EXE/MSI/distributable (version $Version, code $versionCode)..."
    & "$RepoRoot\gradlew.bat" @gradleArgs
    if ($LASTEXITCODE -ne 0) { throw "Gradle release build failed" }

    Write-Host "2. Building Windows MSIX ($Version)..."
    & powershell -ExecutionPolicy Bypass -File "$RepoRoot\desktopApp\packaging\msix\build-msix.ps1" -Version $Version -SkipDistributableBuild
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
