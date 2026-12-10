# Compila o APK do TyreMon sem Gradle, chamando diretamente as ferramentas do Android SDK.
# Uso: powershell -ExecutionPolicy Bypass -File build.ps1 [-Install]
param([switch]$Install)

$ErrorActionPreference = 'Continue'
$root = $PSScriptRoot
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$bt = Join-Path $sdk 'build-tools\36.0.0'
$androidJar = Join-Path $sdk 'platforms\android-36\android.jar'
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$build = Join-Path $root 'build'
$gen = Join-Path $build 'gen'
$classes = Join-Path $build 'classes'
$dex = Join-Path $build 'dex'
$resZip = Join-Path $build 'res.zip'
$unsigned = Join-Path $build 'unaligned.apk'
$aligned = Join-Path $build 'aligned.apk'
$apk = Join-Path $build 'TyreMon.apk'
$keystore = Join-Path $root 'build-keys\debug.keystore'

function Invoke-Step([string]$name, [scriptblock]$block) {
    Write-Host "== $name"
    & $block
    if ($LASTEXITCODE -ne 0) { Write-Host "FALHOU: $name (exit $LASTEXITCODE)"; exit 1 }
}

foreach ($p in @($bt, $androidJar)) { if (-not (Test-Path $p)) { Write-Host "Nao encontrado: $p"; exit 1 } }

if (Test-Path $build) { Remove-Item -Recurse -Force $build }
New-Item -ItemType Directory -Force $gen, $classes, $dex | Out-Null

Invoke-Step 'aapt2 compile' { & "$bt\aapt2.exe" compile --dir (Join-Path $root 'res') -o $resZip }
Invoke-Step 'aapt2 link' {
    & "$bt\aapt2.exe" link -o $unsigned -I $androidJar --manifest (Join-Path $root 'AndroidManifest.xml') `
        --java $gen --min-sdk-version 26 --target-sdk-version 36 --version-code 1 --version-name 1.0 $resZip
}

$sources = @(Get-ChildItem -Path @((Join-Path $root 'src\core'), (Join-Path $root 'src\android'), $gen) -Recurse -Filter '*.java' |
    ForEach-Object { $_.FullName })
Invoke-Step 'javac' {
    & javac -encoding UTF-8 -source 17 -target 17 -Xlint:-options -classpath $androidJar -d $classes $sources
}

$classFiles = @(Get-ChildItem -Path $classes -Recurse -Filter '*.class' | ForEach-Object { $_.FullName })
Invoke-Step 'd8' { & "$bt\d8.bat" --release --min-api 26 --lib $androidJar --output $dex $classFiles }

Invoke-Step 'aapt add classes.dex' {
    Push-Location $dex
    & "$bt\aapt.exe" add $unsigned 'classes.dex' | Out-Null
    $code = $LASTEXITCODE
    Pop-Location
    $global:LASTEXITCODE = $code
}
Invoke-Step 'zipalign' { & "$bt\zipalign.exe" -p -f 4 $unsigned $aligned }

if (-not (Test-Path $keystore)) {
    New-Item -ItemType Directory -Force (Split-Path $keystore) | Out-Null
    # keytool nao esta no javapath do Oracle; procurar em JAVA_HOME ou em Program Files\Java
    $keytool = $null
    if ($env:JAVA_HOME) { $keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe' }
    if (-not $keytool -or -not (Test-Path $keytool)) {
        $keytool = Get-ChildItem 'C:\Program Files\Java\*\bin\keytool.exe' -ErrorAction SilentlyContinue |
            Select-Object -First 1 -ExpandProperty FullName
    }
    if (-not $keytool) { Write-Host 'keytool nao encontrado (defina JAVA_HOME)'; exit 1 }
    Invoke-Step 'keytool' {
        & $keytool -genkeypair -keystore $keystore -storepass android -keypass android -alias tyremon `
            -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=TyreMon Debug' -noprompt
    }
}
Invoke-Step 'apksigner' {
    & "$bt\apksigner.bat" sign --ks $keystore --ks-pass pass:android --key-pass pass:android --out $apk $aligned
}
Write-Host "APK: $apk"

if ($Install) {
    Invoke-Step 'adb install' { & $adb install -r $apk }
}
