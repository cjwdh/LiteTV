$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$bt="tools/android-9"
$jar="tools/android-4.1.1.4.jar"
function Check-Result {if($LASTEXITCODE -ne 0){throw "build error"}}
$dest="out"+[DateTime]::Now.Ticks
New-Item -ItemType Directory "$dest/classes" | Out-Null
java -jar tools/ecj-3.26.0.jar -proc:none -1.7 -encoding UTF-8 -cp "$jar;tools/core-3.3.3.jar" -d "$dest/classes" Main.java Keys.java BeijingTime.java
Check-Result
java -Xmx768m -jar "$bt/lib/dx.jar" --dex "--output=$dest/classes.dex" "$dest/classes" tools/core-3.3.3.jar
Check-Result
& "$bt/aapt.exe" package -M AndroidManifest.xml -I $jar -S res -A assets -F "$dest/base.apk"
Check-Result
Push-Location $dest
& "../$bt/aapt.exe" add base.apk classes.dex
Check-Result
Pop-Location
if(!(Test-Path local.jks)){
$pw=[guid]::NewGuid().ToString('N')
$pw | Set-Content -Encoding ascii local.pass
& keytool.exe -genkeypair -keystore local.jks -alias lite -storepass $pw -keypass $pw -keyalg RSA -keysize 2048 -validity 9000 -dname 'CN=LivingTV'
Check-Result
}
java -jar "$bt/lib/apksigner.jar" sign --ks local.jks --ks-pass file:local.pass --out "$dest/LiteTV.apk" "$dest/base.apk"
Check-Result
java -jar "$bt/lib/apksigner.jar" verify --verbose "$dest/LiteTV.apk"
Check-Result
Copy-Item "$dest/LiteTV.apk" LiteTV.apk -Force
