$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { 'D:\Program Files\AndroidSdk' }
$jdkHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'D:\Program Files\Java\jdk-25.0.4.1+1' }
$env:JAVA_HOME = $jdkHome
$jdk = Join-Path $jdkHome 'bin'
$tools = Join-Path $sdk 'cmdline-tools\latest\bin'
$platform = Join-Path $sdk 'platforms\android-35\android.jar'
$bt = Join-Path $sdk 'build-tools\35.0.0'

# aapt2 is a native binary and fails on non-ASCII paths; build entirely in an ASCII temp dir.
$work = Join-Path $env:TEMP 'fanqie_no_chapter_build'
if (Test-Path $work) { Remove-Item -LiteralPath $work -Recurse -Force }
New-Item -ItemType Directory -Force -Path $work | Out-Null
Copy-Item -LiteralPath (Join-Path $root 'assemble.py') -Destination (Join-Path $work 'assemble.py') -Force
New-Item -ItemType Directory -Force -Path (Join-Path $work 'src') | Out-Null
Copy-Item -Path (Join-Path $root 'app\src\main\java\*') -Destination (Join-Path $work 'src') -Recurse -Force
Copy-Item -LiteralPath (Join-Path $root 'app\src\main\res') -Destination (Join-Path $work 'res') -Recurse -Force
$assetsSrc = Join-Path $root 'app\src\main\assets'
if (Test-Path -LiteralPath $assetsSrc) { Copy-Item -LiteralPath $assetsSrc -Destination (Join-Path $work 'assets') -Recurse -Force } else { New-Item -ItemType Directory -Force -Path (Join-Path $work 'assets') | Out-Null }
Copy-Item -LiteralPath (Join-Path $root 'app\src\main\AndroidManifest.xml') -Destination (Join-Path $work 'AndroidManifest.xml') -Force
Copy-Item -LiteralPath (Join-Path $root 'app\libs\libxposed-api-102.jar') -Destination (Join-Path $work 'api.jar') -Force

$out = Join-Path $work 'build'
New-Item -ItemType Directory -Force -Path $out | Out-Null
Write-Output "STEP 1: install sdk components"
$lic = Join-Path $sdk 'licenses'
New-Item -ItemType Directory -Force -Path $lic | Out-Null
$licFile = Join-Path $lic 'android-sdk-license'
@('8933bad161af4178b1185d1a37fbf41ea5269c55','d56f5187479451eabf01fb78af6dfcb131a6481e','24333f8a63b6825ea9c5514f83c2829b004d1fee') | Set-Content -Encoding ASCII -Path $licFile
& (Join-Path $tools 'sdkmanager.bat') "--sdk_root=$sdk" 'platforms;android-35' 'build-tools;35.0.0'
if ($LASTEXITCODE -ne 0) { throw "sdkmanager failed: $LASTEXITCODE" }

Write-Output "STEP 2: compile java"
$classes = Join-Path $out 'classes'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$sources = Get-ChildItem (Join-Path $work 'src') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& (Join-Path $jdk 'javac.exe') --release 8 -encoding UTF-8 -cp "$platform;$work\api.jar" -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw "javac failed: $LASTEXITCODE" }

Write-Output "STEP 3: dex"
$classFiles = Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& (Join-Path $bt 'd8.bat') --lib $platform --lib (Join-Path $work 'api.jar') --output $out $classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed: $LASTEXITCODE" }

Write-Output "STEP 4: resource + manifest"
$flat = Join-Path $out 'res.flata'
& (Join-Path $bt 'aapt2.exe') compile --dir (Join-Path $work 'res') -o $flat
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed: $LASTEXITCODE" }
$unsigned = Join-Path $out 'unsigned.apk'
& (Join-Path $bt 'aapt2.exe') link -o $unsigned -I $platform --manifest (Join-Path $work 'AndroidManifest.xml') --version-code 7 --version-name 1.0.6 -A (Join-Path $work 'assets') $flat
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed: $LASTEXITCODE" }

Write-Output "STEP 5: assemble apk"
& python (Join-Path $work 'assemble.py') $unsigned (Join-Path $out 'classes.dex') $out
if ($LASTEXITCODE -ne 0) { throw "assemble failed: $LASTEXITCODE" }

Write-Output "STEP 6: sign"
# keystore must persist in project build dir so signature stays stable across rebuilds
$finalDir = Join-Path $root 'build'
New-Item -ItemType Directory -Force -Path $finalDir | Out-Null
$ks = Join-Path $finalDir 'debug.keystore'
if (!(Test-Path $ks)) {
  & (Join-Path $jdk 'keytool.exe') -genkeypair -keystore $ks -storepass android -keypass android -alias androiddebugkey -dname 'CN=jdx805, C=CN' -validity 10000 -keyalg RSA -keysize 2048
}
$signed = Join-Path $out 'fanqie-no-chapter-actions-v1.0.6.apk'
& (Join-Path $bt 'apksigner.bat') sign --ks $ks --ks-pass 'pass:android' --key-pass 'pass:android' --out $signed (Join-Path $out 'assembled.apk')
if ($LASTEXITCODE -ne 0) { throw "apksigner failed: $LASTEXITCODE" }
& (Join-Path $bt 'apksigner.bat') verify --print-certs $signed

$final = Join-Path $finalDir 'fanqie-no-chapter-actions-v1.0.6.apk'
Copy-Item -LiteralPath $signed -Destination $final -Force
Get-Item $final | Select-Object FullName,Length
