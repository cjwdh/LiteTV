# Local inspection only. Never installs the input APK.
param([Parameter(Mandatory=$true)][string]$Apk)
$ErrorActionPreference = 'Stop'
$file = (Get-Item -LiteralPath $Apk -ErrorAction Stop).FullName
$tools = Join-Path $PSScriptRoot 'tools/android-9'
$info = & (Join-Path $tools 'aapt.exe') dump badging $file
if($LASTEXITCODE -ne 0){throw 'Cannot read Android manifest'}
$pkg = $info | Where-Object {$_ -match '^package: name='} | Select-Object -First 1
if($pkg -notmatch "^package: name='com\.ktcp\.svideo' versionCode='([0-9]+)' versionName='([^']+)'"){throw 'Not a direct update for com.ktcp.svideo'}
$code=[long]$Matches[1]
$version=$Matches[2]
$min=$info | Where-Object {$_ -match '^sdkVersion:'} | Select-Object -First 1
if($min -notmatch "^sdkVersion:'([0-9]+)'"){throw 'Cannot verify minSdk'}
$sdk=[int]$Matches[1]
if($sdk -gt 19){throw 'Requires a newer Android version'}
$abi=$info | Where-Object {$_ -match '^native-code:'} | Select-Object -First 1
if($abi -and $abi -notmatch "'armeabi(-v7a)?'"){throw 'No 32-bit ARM native libraries'}
$cert=& java -jar (Join-Path $tools 'lib/apksigner.jar') verify --min-sdk-version 19 --max-sdk-version 19 --print-certs $file
if($LASTEXITCODE -ne 0){throw 'Signature check on API 19 failed'}
$signers=@($cert | Where-Object {$_ -match '^Signer #\d+ certificate SHA-256 digest:'})
if($signers.Count -ne 1 -or $signers[0] -notmatch 'digest: 42bb7203cd3f7ecc02f265e53221c97227f75048645f80f0815ea59d2ca9d44d$'){throw 'Signer differs from the installed 7.0.2.30001 backup'}
[pscustomobject]@{
 Package='com.ktcp.svideo'
 Version=$version
 VersionCode=$code
 NewerThanBackup=($code -gt 11440)
 MinSDK=$sdk
 ABI=$abi
 MatchesBackupSigner=$true
 FileSHA256=(Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash
}
