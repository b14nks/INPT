param(
 [string]$Tools = "$PSScriptRoot/../.tools",
 [switch]$Release,
 [switch]$InitializeReleaseKey,
 [switch]$VerifyOnly
)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
if($InitializeReleaseKey -and (!$Release -or $VerifyOnly)){throw 'Use -InitializeReleaseKey with -Release only'}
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
New-Item -ItemType Directory "$out/classes","$out/tests","$out/generated" | Out-Null
Invoke-BuildStep aapt package -m -f -M AndroidManifest.xml -A assets -S res -I $platform -J "$out/generated" -F "$out/base.apk"
$sources=(Get-ChildItem src/*.java).FullName
Invoke-BuildStep javac -encoding UTF-8 --release 8 -classpath $platform -d "$out/classes" "$out/generated/dev/quietkeys/input/R.java" @sources
Invoke-BuildStep javac -encoding UTF-8 --release 8 -classpath "$out/classes" -d "$out/tests" tests/EngineTest.java tests/InputBenchmark.java
Invoke-BuildStep java -cp "$out/classes;$out/tests" dev.quietkeys.input.EngineTest
Invoke-BuildStep jar cf "$out/code.jar" -C "$out/classes" .
Invoke-BuildStep d8.bat --min-api 26 --lib $platform --output $out "$out/code.jar"
Push-Location $out
try {Invoke-BuildStep aapt add base.apk classes.dex} finally {Pop-Location}
Invoke-BuildStep zipalign -f 4 "$out/base.apk" "$out/aligned.apk"
Invoke-BuildStep zipalign -c 4 "$out/aligned.apk"
if($VerifyOnly){return}

# New signing identities are local to this Windows user. Never replace a release key implicitly.
$kind=if($Release){'release'}else{'debug'}
$name=if($Release){'INPT-release.apk'}else{'INPT.apk'}
$folder=Join-Path $env:LOCALAPPDATA 'INPT/Signing'
$key=Join-Path $folder "$kind.p12"
$protected=Join-Path $folder "$kind.dpapi"
if(!$Release -and (Test-Path "$toolsPath/quietkeys-debug.jks")){
 $key="$toolsPath/quietkeys-debug.jks"
}
if($InitializeReleaseKey -and ((Test-Path $key) -or (Test-Path $protected))){throw 'Release identity already exists'}
try {
 if(!(Test-Path $key)){
  if($Release -and !$InitializeReleaseKey){throw 'Missing release key. Restore it or explicitly initialize a first signing identity.'}
  if(Test-Path $protected){throw 'Credential exists without a key. Restore the key.'}
  New-Item -Type Directory -Force $folder | Out-Null
  $bytes=New-Object byte[] 36
  $rng=[Security.Cryptography.RandomNumberGenerator]::Create()
  try {$rng.GetBytes($bytes)} finally {$rng.Dispose()}
  $env:INPT_SIGNING_SECRET=[Convert]::ToBase64String($bytes)
  [Array]::Clear($bytes,0,$bytes.Length)
  ConvertTo-SecureString $env:INPT_SIGNING_SECRET -AsPlainText -Force | ConvertFrom-SecureString | Set-Content "$out/pending.dpapi"
  Invoke-BuildStep keytool -genkeypair -keystore $key -storetype PKCS12 '-storepass:env' INPT_SIGNING_SECRET -alias inpt -keyalg RSA -keysize 3072 -validity 12000 -dname "CN=INPT $kind"
  Move-Item -LiteralPath "$out/pending.dpapi" -Destination $protected
 }elseif(Test-Path $protected){
  $secret=Get-Content $protected | ConvertTo-SecureString
  $env:INPT_SIGNING_SECRET=[Net.NetworkCredential]::new('',$secret).Password
 }else{throw 'Missing local signing credential. Restore it before signing.'}
 Invoke-BuildStep apksigner.bat sign --ks $key --ks-pass env:INPT_SIGNING_SECRET --out "$out/$name" "$out/aligned.apk"
}finally{
 Remove-Item Env:INPT_SIGNING_SECRET -ErrorAction SilentlyContinue
}
Invoke-BuildStep apksigner.bat verify --verbose --print-certs "$out/$name"
Invoke-BuildStep zipalign -c 4 "$out/$name"
Copy-Item "$out/$name" $name -Force
Compress-Archive -Path src,res,tests,assets,AndroidManifest.xml,build.ps1,README.md -DestinationPath INPT-source.zip -Force
