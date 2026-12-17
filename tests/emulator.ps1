param([string]$Serial='emulator-5574',[string]$Tools="$PSScriptRoot/../../.tools",[string]$Adb="$PSScriptRoot/../../.tools/qk-sdk/platform-tools/adb.exe")
$ErrorActionPreference='Stop'
if($Serial -notmatch '^emulator-\d+$'){throw 'Use a dedicated Android emulator'}
$toolsPath=(Resolve-Path $Tools).Path
$env:JAVA_HOME=(Get-Item "$toolsPath/jdk*/bin/java.exe" | Select-Object -First 1).Directory.Parent.FullName
$env:Path="$env:JAVA_HOME\bin;$toolsPath\android-15;$env:Path"
$platform="$toolsPath/android-35/android.jar"
function Invoke-TestTool {
 $tool,$parameters=$args
 & $tool @parameters
 if($LASTEXITCODE){throw "$tool failed"}
}
$source="$PSScriptRoot/android"
$out="$PSScriptRoot/../build/checks-"+[guid]::NewGuid().ToString()
New-Item -Type Directory "$out/classes" | Out-Null
Push-Location $out
try{
 Invoke-TestTool javac --release 8 -encoding UTF-8 -cp $platform -d classes "$source/Fields.java" "$source/Runner.java"
 Invoke-TestTool jar cf fields.jar -C classes .
 Invoke-TestTool d8.bat --min-api 26 --lib $platform --output . fields.jar
 Invoke-TestTool aapt package -f -M "$source/AndroidManifest.xml" -I $platform -F base.apk
 Invoke-TestTool aapt add base.apk classes.dex
 Invoke-TestTool zipalign -f 4 base.apk aligned.apk
 $env:INPT_CHECK_SECRET=[guid]::NewGuid().ToString()
 Invoke-TestTool keytool -genkeypair -keystore test.p12 -storetype PKCS12 '-storepass:env' INPT_CHECK_SECRET -alias checks -keyalg RSA -validity 2 -dname "CN=INPT test fixture"
 Invoke-TestTool apksigner.bat sign --ks test.p12 --ks-pass env:INPT_CHECK_SECRET --out test.apk aligned.apk
 Invoke-TestTool $Adb -s $Serial install --no-incremental test.apk
 try{
  $result=Invoke-TestTool $Adb -s $Serial shell am instrument -w local.inpt.checks/.Runner
  $result
  if("$result" -notmatch 'All field, gesture and 20 theme checks passed'){throw 'Instrumentation failed'}
 }finally{Invoke-TestTool $Adb -s $Serial uninstall local.inpt.checks}
}finally{Remove-Item Env:INPT_CHECK_SECRET -ErrorAction SilentlyContinue;Pop-Location}
