[CmdletBinding(DefaultParameterSetName = 'Build')]
param(
    [Parameter(ParameterSetName = 'Build')]
    [string]$Keystore = (Join-Path $env:USERPROFILE '.android\kayque-auto-os-release.p12'),

    [Parameter(ParameterSetName = 'Build')]
    [string]$KeyAlias = 'kayque-auto-os',

    [Parameter(Mandatory = $true, ParameterSetName = 'Verify')]
    [string]$VerifyApk,

    [string]$SdkRoot,
    [string]$BuildToolsVersion
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Invoke-Checked {
    param([string]$Executable, [string[]]$Arguments)
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "Command failed ($LASTEXITCODE): $Executable"
    }
}

function Get-CheckedOutput {
    param([string]$Executable, [string[]]$Arguments)
    $lines = & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "Command failed ($LASTEXITCODE): $Executable"
    }
    return ($lines -join "`n")
}

$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
if (-not $SdkRoot) {
    if ($env:ANDROID_HOME) {
        $SdkRoot = $env:ANDROID_HOME
    } elseif ($env:ANDROID_SDK_ROOT) {
        $SdkRoot = $env:ANDROID_SDK_ROOT
    } else {
        $SdkRoot = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
    }
}
$buildToolsRoot = Join-Path $SdkRoot 'build-tools'
if ($BuildToolsVersion) {
    if ($BuildToolsVersion -notmatch '^\d+\.\d+\.\d+$') {
        throw 'BuildToolsVersion must be a stable numeric version.'
    }
    $buildTools = Join-Path $buildToolsRoot $BuildToolsVersion
} else {
    $selected = Get-ChildItem -LiteralPath $buildToolsRoot -Directory |
        Where-Object {
            $_.Name -match '^\d+\.\d+\.\d+$' -and
            (Test-Path -LiteralPath (Join-Path $_.FullName 'apksigner.bat')) -and
            (Test-Path -LiteralPath (Join-Path $_.FullName 'zipalign.exe')) -and
            (Test-Path -LiteralPath (Join-Path $_.FullName 'aapt2.exe'))
        } |
        Sort-Object { [version]$_.Name } -Descending |
        Select-Object -First 1
    if (-not $selected) { throw 'Android SDK Build Tools not found.' }
    $buildTools = $selected.FullName
}
$aapt = Join-Path $buildTools 'aapt2.exe'
$zipalign = Join-Path $buildTools 'zipalign.exe'
$signer = Join-Path $buildTools 'apksigner.bat'
foreach ($tool in @($aapt, $zipalign, $signer)) {
    if (-not (Test-Path -LiteralPath $tool -PathType Leaf)) {
        throw "Required SDK tool not found: $tool"
    }
}

function Test-PilotManifest {
    param([string]$Apk)
    $badging = Get-CheckedOutput $aapt @('dump', 'badging', $Apk)
    $manifest = Get-CheckedOutput $aapt @('dump', 'xmltree', '--file', 'AndroidManifest.xml', $Apk)

    if ($badging -notmatch "(?m)^package: name='dev\.kayquemiguel\.autoos'\s") {
        throw 'Unexpected APK application ID.'
    }
    if ($badging -notmatch "(?m)^(?:minSdkVersion|sdkVersion):'23'\s*$") {
        throw 'Unexpected minSdkVersion. Expected API 23.'
    }
    if ($badging -match '(?m)^application-debuggable\s*$' -or
        $manifest -match 'android:debuggable\([^)]*\)=(?:true|0xffffffff)' -or
        $manifest -match 'android:testOnly\([^)]*\)=(?:true|0xffffffff)' -or
        $manifest -match 'MediaDemoService|NavigationFixtureActivity|RadioFixtureActivity|AndroidJUnitRunner') {
        throw 'Debug or test components detected. Do not distribute this APK.'
    }
    if ($manifest -notmatch 'android\.intent\.category\.HOME' -or
        $manifest -notmatch 'android\.intent\.category\.LAUNCHER') {
        throw 'Expected HOME and LAUNCHER intent categories are missing.'
    }
    Write-Host 'Release manifest verified.'
    $badging -split "`n" |
        Where-Object { $_ -match '^(package:|minSdkVersion:|sdkVersion:|targetSdkVersion:)' } |
        ForEach-Object { Write-Host $_ }
}

function Test-SignedPilot {
    param([string]$Apk)
    Test-PilotManifest $Apk
    Invoke-Checked $zipalign @('-c', '-P', '16', '4', $Apk)
    Invoke-Checked $signer @('verify', '--verbose', '--print-certs', '--min-sdk-version', '23', $Apk)
}

if ($PSCmdlet.ParameterSetName -eq 'Verify') {
    $existing = (Resolve-Path -LiteralPath $VerifyApk).Path
    Test-SignedPilot $existing
    Get-FileHash -LiteralPath $existing -Algorithm SHA256
    return
}

if (-not (Test-Path -LiteralPath $Keystore -PathType Leaf)) {
    throw 'Release keystore not found. Create it using the documented keytool command first.'
}
$keyPath = (Resolve-Path -LiteralPath $Keystore).Path
$repoPrefix = $repo.TrimEnd('\', '/') + [IO.Path]::DirectorySeparatorChar
if ($keyPath.StartsWith($repoPrefix, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Store the signing keystore outside the Git repository.'
}

$outDir = Join-Path $repo 'dist\pilot'
$finalApk = Join-Path $outDir 'KayqueAutoOS-pilot.apk'
$hashFile = Join-Path $outDir 'KayqueAutoOS-pilot.apk.sha256'
if ((Test-Path -LiteralPath $finalApk) -or (Test-Path -LiteralPath $hashFile)) {
    throw "A previous pilot exists in $outDir. Archive it before generating another."
}

Push-Location $repo
try {
    Invoke-Checked (Join-Path $repo 'gradlew.bat') @('assembleRelease', 'testDebugUnitTest')
    $releaseDir = Join-Path $repo 'app\build\outputs\apk\release'
    $unsigned = Join-Path $releaseDir 'app-release-unsigned.apk'
    if (-not (Test-Path -LiteralPath $unsigned -PathType Leaf)) {
        throw 'Expected app-release-unsigned.apk not found. Inspect Gradle release output.'
    }
    Test-PilotManifest $unsigned
    $aligned = Join-Path $releaseDir 'pilot-aligned.apk'
    $signed = Join-Path $releaseDir 'pilot-signed.apk'
    Invoke-Checked $zipalign @('-f', '-P', '16', '4', $unsigned, $aligned)
    # apksigner prompts for the keystore password. Never pass passwords on the command line.
    Invoke-Checked $signer @('sign', '--ks', $keyPath, '--ks-key-alias', $KeyAlias,
        '--min-sdk-version', '23', '--out', $signed, $aligned)
    Test-SignedPilot $signed

    New-Item -ItemType Directory -Path $outDir -Force | Out-Null
    Copy-Item -LiteralPath $signed -Destination $finalApk
    $hash = (Get-FileHash -LiteralPath $finalApk -Algorithm SHA256).Hash.ToLowerInvariant()
    Set-Content -LiteralPath $hashFile -Value "$hash  KayqueAutoOS-pilot.apk" -Encoding ASCII
    Write-Host ""
    Write-Host "PILOT APK: $finalApk" -ForegroundColor Green
    Write-Host "SHA-256: $hash"
    Write-Host 'Physical device validation is still required.'
} finally {
    Pop-Location
}
