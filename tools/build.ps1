# Builds the APK on a Windows laptop with Android Studio installed. Run from anywhere:
#   powershell -ExecutionPolicy Bypass -File tools\build.ps1
# The first run fetches the models and the Mirage engine that GitHub's build makes for itself; later runs reuse them.
# Never touches the phone.
param([string[]]$Tasks = @("assembleDebug", "testDebugUnitTest"))
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
Set-Location $root

$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
# A temp folder in here: with the Windows one, Java couldn't open its local socket.
$env:TEMP = "$root\build\tmp"
$env:TMP = $env:TEMP
New-Item -ItemType Directory -Force $env:TEMP | Out-Null
foreach ($p in $env:JAVA_HOME, $env:ANDROID_HOME) { if (-not (Test-Path $p)) { throw "Not found: $p" } }

# YOLO and the Mirage weights: taken from the latest published APK.
$models = "$root\app\src\main\assets\models"
$fromApk = "yolo11n_float16.tflite", "mirage.cact"
if ($fromApk | Where-Object { -not (Test-Path "$models\$_") }) {
    $apk = "$env:TEMP\om7-tracker-models.apk"
    Write-Host "Getting models from the latest release..."
    & curl.exe -fL --retry 3 -o $apk "https://github.com/lochan28/om7-tracker/releases/download/latest/om7-tracker.apk"
    if ($LASTEXITCODE -ne 0) { throw "Download failed" }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [IO.Compression.ZipFile]::OpenRead($apk)
    try {
        foreach ($m in $fromApk) {
            $e = $zip.GetEntry("assets/models/$m")
            if ($e) { [IO.Compression.ZipFileExtensions]::ExtractToFile($e, "$models\$m", $true) } else { Write-Warning "$m isn't in the release: that feature stays off" }
        }
    } finally { $zip.Dispose() }
    Remove-Item $apk
}

# Mirage engine library: cactus-compute 4.4.0 carries engine 4.2.2. Keep in step with .github/workflows/build.yml.
$package = "4.4.0"
$cactus = "$root\app\src\main\cpp\cactus"
$marker = "$cactus\version.txt"
if (-not (Test-Path "$cactus\libcactus.a") -or -not (Test-Path $marker) -or (Get-Content $marker) -ne $package) {
    Write-Host "Getting the Mirage engine..."
    $py = Get-ChildItem "$env:LOCALAPPDATA\Python\pythoncore-*\python.exe", "$env:LOCALAPPDATA\Programs\Python\Python3*\python.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $py) { throw "Python not found" }
    $venv = "$root\build\mirage-venv"
    & $py.FullName -m venv $venv
    & "$venv\Scripts\python.exe" -m pip install --quiet "cactus-compute==$package" huggingface_hub
    if ($LASTEXITCODE -ne 0) { throw "Couldn't install cactus-compute" }
    New-Item -ItemType Directory -Force $cactus | Out-Null
    $code = @"
import shutil, sys
from cactus.agent import fetch
for p in fetch.download_platform('android-arm64', sys.argv[1]):
    if p.endswith(('.a', '.h')): shutil.copy(p, sys.argv[2])
"@
    $file = "$venv\fetch_engine.py"
    Set-Content $file $code -Encoding ascii
    & "$venv\Scripts\python.exe" $file "$venv\engine" $cactus
    if ($LASTEXITCODE -ne 0) { throw "Couldn't get the Mirage engine" }
    Set-Content $marker $package
}

$t = Get-Date
& "$root\gradlew.bat" --console=plain "-Dorg.gradle.daemon.idletimeout=600000" @Tasks # frees its memory after 10 idle minutes
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Write-Host ("Built in {0:n0} s: app\build\outputs\apk\debug\app-debug.apk" -f ((Get-Date) - $t).TotalSeconds)
