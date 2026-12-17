param([string]$Tools = "$PSScriptRoot/../.tools")
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$toolsPath=(Resolve-Path $Tools).Path
$env:JAVA_HOME=(Get-Item "$toolsPath/jdk*/bin/java.exe" | Select-Object -First 1).Directory.Parent.FullName
$env:Path="$env:JAVA_HOME\bin;$toolsPath\android-15;$env:Path"
$platform="$toolsPath/android-35/android.jar"
function Invoke-BuildStep {
 $program,$parameters=$args
 & $program @parameters
 if($LASTEXITCODE){throw "$program failed"}
}
$out="build/"+[guid]::NewGuid().ToString()
New-Item -ItemType Directory "$out/classes","$out/tests" | Out-Null
$sources=(Get-ChildItem src/*.java).FullName
Invoke-BuildStep javac -encoding UTF-8 --release 8 -classpath $platform -d "$out/classes" @sources
Invoke-BuildStep javac -encoding UTF-8 --release 8 -classpath "$out/classes" -d "$out/tests" tests/EngineTest.java
Invoke-BuildStep java -cp "$out/classes;$out/tests" dev.quietkeys.input.EngineTest
Invoke-BuildStep jar cf "$out/code.jar" -C "$out/classes" .
Invoke-BuildStep d8.bat --min-api 26 --lib $platform --output $out "$out/code.jar"
Invoke-BuildStep aapt package -f -M AndroidManifest.xml -A assets -S res -I $platform -F "$out/base.apk"
Push-Location $out
try {Invoke-BuildStep aapt add base.apk classes.dex} finally {Pop-Location}
Invoke-BuildStep zipalign -f 4 "$out/base.apk" "$out/aligned.apk"
$key="$toolsPath/quietkeys-debug.jks"
if(!(Test-Path $key)){
 Invoke-BuildStep keytool -genkeypair -keystore $key -storepass android -keypass android -alias quietkeys -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=INPT Debug"
}
Invoke-BuildStep apksigner.bat sign --ks $key --ks-pass pass:android --out "$out/INPT.apk" "$out/aligned.apk"
Invoke-BuildStep apksigner.bat verify --verbose "$out/INPT.apk"
Invoke-BuildStep zipalign -c 4 "$out/INPT.apk"
Copy-Item "$out/INPT.apk" INPT.apk -Force
Compress-Archive -Path src,res,tests,assets,AndroidManifest.xml,build.ps1,README.md -DestinationPath INPT-source.zip -Force
