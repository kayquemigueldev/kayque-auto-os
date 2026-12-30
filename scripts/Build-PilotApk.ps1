[CmdletBinding(DefaultParameterSetName = 'Build')]
param(
    [Parameter(ParameterSetName = 'Build')]
    [string]$Keystore = (Join-Path $env:USERPROFILE '.android\kayque-auto-os-release.p12'),

    [Parameter(ParameterSetName = 'Build')]
    [string]$KeyAlias = 'kayque-auto-os',

    [Parameter(ParameterSetName = 'Build')]
    [string]$ReleaseVersion,

    [Parameter(ParameterSetName = 'Build')]
    [string]$PreviousApk,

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
        $manifest -match 'MediaDemoService|NavigationFixtureActivity|RadioFixtureActivity|BluetoothFixtureActivity|AndroidJUnitRunner') {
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

function Get-ApkIdentity {
    param([string]$Apk)
    $badging = Get-CheckedOutput $aapt @('dump', 'badging', $Apk)
    $match = [regex]::Match($badging, "(?m)^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'")
    if (-not $match.Success -or $match.Groups[1].Value -ne 'dev.kayquemiguel.autoos') {
        throw 'Could not verify APK package and version.'
    }
    return [pscustomobject]@{
        VersionCode = [long]$match.Groups[2].Value
        VersionName = $match.Groups[3].Value
    }
}

function Get-ApkSignerFingerprint {
    param([string]$Apk)
    $certificates = Get-CheckedOutput $signer @('verify', '--print-certs', '--min-sdk-version', '23', $Apk)
    $digests = [regex]::Matches($certificates, '(?im)^Signer #\d+ certificate SHA-256 digest:[ \t]*([0-9a-f]{64})[ \t]*$')
    if ($digests.Count -ne 1) {
        throw 'Expected exactly one verified APK signing certificate.'
    }
    return $digests[0].Groups[1].Value.ToLowerInvariant()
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

$previousIdentity = $null
$previousFingerprint = $null
if ($ReleaseVersion) {
    if ($ReleaseVersion -notmatch '^\d+\.\d+\.\d+(?:-(?:alpha|beta|rc)\d+)?$') {
        throw 'ReleaseVersion must be a safe semantic version, e.g. 2.0.0-rc1.'
    }
    if (-not $PreviousApk) { throw 'Supply -PreviousApk to verify the existing signing certificate.' }
    $previousPath = (Resolve-Path -LiteralPath $PreviousApk).Path
    Test-PilotManifest $previousPath
    $previousIdentity = Get-ApkIdentity $previousPath
    $previousFingerprint = Get-ApkSignerFingerprint $previousPath
    $outDir = Join-Path $repo "dist\releases\v$ReleaseVersion"
    $apkName = "KayqueAutoOS-v$ReleaseVersion.apk"
} else {
    if ($PreviousApk) { throw '-PreviousApk requires -ReleaseVersion.' }
    $outDir = Join-Path $repo 'dist\pilot'
    $apkName = 'KayqueAutoOS-pilot.apk'
}
$finalApk = Join-Path $outDir $apkName
$hashFile = Join-Path $outDir "$apkName.sha256"
if ((Test-Path -LiteralPath $finalApk) -or (Test-Path -LiteralPath $hashFile)) {
    throw "An artifact already exists in $outDir. It will not be overwritten."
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
    $identity = Get-ApkIdentity $unsigned
    if ($ReleaseVersion) {
        if ($identity.VersionName -cne $ReleaseVersion) {
            throw 'Built APK versionName does not match -ReleaseVersion.'
        }
        if ($identity.VersionCode -le $previousIdentity.VersionCode) {
            throw 'Built APK versionCode must exceed the previous APK versionCode.'
        }
    }
    $aligned = Join-Path $releaseDir 'pilot-aligned.apk'
    $signed = Join-Path $releaseDir 'pilot-signed.apk'
    Invoke-Checked $zipalign @('-f', '-P', '16', '4', $unsigned, $aligned)
    # apksigner prompts for the keystore password. Never pass passwords on the command line.
    Invoke-Checked $signer @('sign', '--ks', $keyPath, '--ks-key-alias', $KeyAlias,
        '--min-sdk-version', '23', '--out', $signed, $aligned)
    Test-SignedPilot $signed
    if ($ReleaseVersion) {
        $signedFingerprint = Get-ApkSignerFingerprint $signed
        if ($signedFingerprint -ne $previousFingerprint) {
            throw 'Signing certificate differs from the previous APK. Release artifact not published.'
        }
        Write-Host 'Previous APK signing certificate matches.' -ForegroundColor Green
    }

    New-Item -ItemType Directory -Path $outDir -Force | Out-Null
    # Copy without overwrite, including if another build created the file in the meantime.
    [IO.File]::Copy($signed, $finalApk, $false)
    $hash = (Get-FileHash -LiteralPath $finalApk -Algorithm SHA256).Hash.ToLowerInvariant()
    $checksum = [Text.Encoding]::ASCII.GetBytes("$hash  $apkName`r`n")
    $stream = [IO.File]::Open($hashFile, [IO.FileMode]::CreateNew)
    try { $stream.Write($checksum, 0, $checksum.Length) }
    finally { $stream.Dispose() }
    Write-Host ""
    Write-Host "PILOT APK: $finalApk" -ForegroundColor Green
    Write-Host "SHA-256: $hash"
    Write-Host 'Physical device validation is still required.'
} finally {
    Pop-Location
}
