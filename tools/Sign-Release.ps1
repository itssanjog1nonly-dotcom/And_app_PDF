# Use the v1.2.0 release key with an Android proof of rotation from the tablet build.
# The default password file is protected by the current Windows user profile.
[CmdletBinding()]
param(
    [string]$SigningDir = "$env:USERPROFILE\.android\PdfScrollReader",
    [string]$Sdk = "$env:LOCALAPPDATA\Android\Sdk",
    [switch]$InitializeLineage,
    [switch]$PromptForPassword
)
$KeyStore = Join-Path $SigningDir 'release.p12'
$KeyAlias = 'pdfscrollreader'
$Lineage = Join-Path $SigningDir 'release.lineage'
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$dir = Join-Path $root 'app\build\outputs\apk\release'
$meta = Get-Content -LiteralPath "$dir\output-metadata.json" -Raw | ConvertFrom-Json
$version = $meta.elements[0].versionName
if ($meta.applicationId -ne 'com.sanjog.pdfscrollreader' -or $meta.variantName -ne 'release' -or
    $version -notmatch '^\d+\.\d+\.\d+$' -or $meta.elements.Count -ne 1) {
    throw 'Expected a single PdfScrollReader release APK.'
}
$unsigned = Join-Path $dir 'app-release-unsigned.apk'
$out = Join-Path $dir "PdfScrollReader-v$version.apk"
$bt = Join-Path $Sdk 'build-tools\36.0.0'
$signer = Join-Path $bt 'apksigner.bat'
$keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
$KeyStore = (Resolve-Path -LiteralPath $KeyStore).Path
$legacy = "$env:USERPROFILE\.android\debug.keystore"
$oldCert = 'f4eedc43cda9485ce533b3f2378ba92ec39ca9172763d50155ecfa120854405d'
$releaseCert = '9e98293630996d44c7c13476931f289bbc5da11eb75ab9ada896b031b548d4f7'
function Assert-Success([string]$Step) {
    if ($LASTEXITCODE -ne 0) { throw "$Step failed (exit $LASTEXITCODE)." }
}

function Confirm-Certificate($file, $aliasName, $passwordVar, $expected) {
    $info = & $keytool '-J-Duser.language=en' -list -v -keystore $file -alias $aliasName -storepass:env $passwordVar
    if ($LASTEXITCODE -ne 0) {
        if ($info -match 'password was incorrect|password is incorrect|password verification failed') {
            throw "Keystore password rejected for $aliasName."
        }
        if ($info -match 'does not exist') { throw "Missing keystore or alias: $aliasName." }
        throw "Cannot open keystore for $aliasName (keytool exit $LASTEXITCODE)."
    }
    if ((($info -join '') -replace ':','') -notmatch $expected) {
        throw 'Signing certificate does not match the published build.'
    }
}

function Read-LocalPassword([string]$Message) {
    # The secure Windows prompt never writes a password to the terminal or a file.
    $credential = Get-Credential -UserName $KeyAlias -Message $Message
    if (!$credential -or !$credential.Password.Length) { throw 'Signing cancelled.' }
    return $credential.GetNetworkCredential().Password
}

$badging = & "$bt\aapt.exe" dump badging $unsigned
Assert-Success 'APK inspection'
if (($badging -match '^application-debuggable') -or
    $badging[0] -notlike "package: name='com.sanjog.pdfscrollreader' versionCode='$($meta.elements[0].versionCode)' versionName='$version' *") {
    throw 'Unexpected package, version or debuggable APK.'
}
& "$bt\zipalign.exe" -c -P 16 4 $unsigned
Assert-Success 'APK alignment'
if (!(Test-Path -LiteralPath $Lineage) -and !$InitializeLineage) {
    throw 'Restore the backed up lineage. Use -InitializeLineage only for the initial migration.'
}

try {
    if (!(Test-Path -LiteralPath $Lineage)) {
        $env:PSR_LEGACY = 'android'
        Confirm-Certificate $legacy 'androiddebugkey' 'PSR_LEGACY' $oldCert
    }
    if ($PromptForPassword) {
        $env:PSR_STORE = Read-LocalPassword "PdfScrollReader $version - password for $KeyStore"
    } else {
        $protected = Get-Content -LiteralPath (Join-Path $SigningDir 'release.dpapi') -Raw
        $password = ConvertTo-SecureString $protected.Trim()
        $env:PSR_STORE = [System.Net.NetworkCredential]::new('', $password).Password
    }
    Confirm-Certificate $KeyStore $KeyAlias 'PSR_STORE' $releaseCert
    $keyArgs = @('--ks', $KeyStore, '--ks-key-alias', $KeyAlias,
        '--ks-pass', 'env:PSR_STORE', '--key-pass', 'env:PSR_STORE')
    if (!(Test-Path -LiteralPath $Lineage)) {
        # Android checks permission ownership as well as app data on an in-place upgrade.
        $rotateArgs = @('rotate', '--out', $Lineage, '--old-signer', '--ks', $legacy,
            '--ks-key-alias', 'androiddebugkey', '--ks-pass', 'env:PSR_LEGACY',
            '--key-pass', 'env:PSR_LEGACY', '--set-installed-data', 'true',
            '--set-rollback', 'false', '--set-shared-uid', 'false',
            '--set-permission', 'true', '--set-auth', 'false', '--new-signer')
        & $signer @rotateArgs @keyArgs
        Assert-Success 'Signing lineage creation'
    }
    $lineageInfo = & $signer lineage --in $Lineage --print-certs
    Assert-Success 'Lineage inspection'
    if (!($lineageInfo -match $oldCert) -or !($lineageInfo -match $releaseCert)) {
        throw 'Unexpected certificate lineage.'
    }
    # All supported versions (API 31+) understand v3 proof of rotation.
    $signArgs = @('sign', '--lineage', $Lineage, '--rotation-min-sdk-version', '28',
        '--v1-signing-enabled', 'false', '--v2-signing-enabled', 'false',
        '--v3-signing-enabled', 'true', '--v4-signing-enabled', 'false', '--out', $out)
    & $signer @signArgs @keyArgs $unsigned
    Assert-Success 'APK signing'
} finally {
    $env:PSR_STORE = $null
    if ($password) { $password.Dispose() }
    $env:PSR_LEGACY = $null
}
$result = & $signer verify --verbose --print-certs --min-sdk-version 31 $out
Assert-Success 'APK signature verification'
if (!($result -match "Signer #1 certificate SHA-256 digest: $releaseCert")) {
    throw 'Unexpected final signer.'
}
$result | Select-String 'Verified using v3 scheme|SHA-256 digest'
Get-FileHash -LiteralPath $out -Algorithm SHA256 | Format-List
