<#
Script: install_and_run.ps1
Purpose: Build the project, install the debug APK to a device, grant runtime permissions, launch the app and tail logcat.
Usage examples (PowerShell):
  # Use default device (if only one connected)
  .\scripts\install_and_run.ps1

  # Specify device serial
  .\scripts\install_and_run.ps1 -Serial 10HBCG03NF001XS

  # Force using Android Studio JBR for this session (recommended if you encountered Java 25 issues)
  .\scripts\install_and_run.ps1 -UseJbr

  # Combine options
  .\scripts\install_and_run.ps1 -Serial 10HBCG03NF001XS -UseJbr
#>
param(
    [string] $Serial = $env:ANDROID_SERIAL,
    [switch] $UseJbr
)

# Move to project root (script assumed to be in <project>/scripts)
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Definition
$projectDir = Resolve-Path (Join-Path $scriptDir '..')
Set-Location $projectDir
Write-Host "Project dir: $projectDir"

# Try to read sdk.dir from local.properties
$localProps = Join-Path $projectDir 'local.properties'
$sdk = $null
if (Test-Path $localProps) {
    $line = Select-String -Path $localProps -Pattern '^sdk.dir=' -SimpleMatch -ErrorAction SilentlyContinue
    if ($line) {
        $sdk = $line.Line -replace '^sdk.dir=', ''
        # Unescape backslashes if local.properties contains escaped backslashes (e.g. C\:\\Users\\...)
        $sdk = $sdk -replace '\\', '\'
        $sdk = $sdk.Trim()
        Write-Host "Found SDK dir in local.properties: $sdk"
    }
}

# Determine adb path
if ($sdk -and (Test-Path (Join-Path $sdk 'platform-tools\adb.exe'))) {
    $adb = Join-Path $sdk 'platform-tools\adb.exe'
} else {
    # fallback to adb in PATH
    $adb = 'adb'
}
Write-Host "Using adb: $adb"

# Optionally set JAVA_HOME to Android Studio JBR for this session
if ($UseJbr) {
    $jbr = 'C:\Program Files\Android\Android Studio\jbr'
    if (Test-Path $jbr) {
        $env:JAVA_HOME = $jbr
        $env:Path = "$env:JAVA_HOME\bin;" + ($env:Path -split ';' | Where-Object { $_ -and ($_ -notmatch 'Common Files\\Oracle\\Java\\javapath') } -join ';')
        Write-Host "Temporarily set JAVA_HOME=$jbr"
        java -version
    } else {
        Write-Warning "Android Studio JBR not found at $jbr. Skipping JAVA_HOME change."
    }
}

# Stop any running Gradle daemons to avoid JVM mismatches
Write-Host "Stopping Gradle daemons..."
.\gradlew.bat --stop

# Build
Write-Host "Building debug APK..."
$build = .\gradlew.bat assembleDebug
if ($LASTEXITCODE -ne 0) {
    Write-Error "Gradle build failed. See output above."
    exit 1
}
Write-Host "Build finished."

# APK path
$apk = Join-Path $projectDir 'app\build\outputs\apk\debug\app-debug.apk'
if (-not (Test-Path $apk)) {
    Write-Error "APK not found at $apk"
    exit 1
}

# Install APK
if ($Serial) {
    Write-Host "Installing APK to device $Serial..."
    & $adb -s $Serial install -r $apk
} else {
    Write-Host "Installing APK to default device..."
    & $adb install -r $apk
}
if ($LASTEXITCODE -ne 0) {
    Write-Error "adb install failed."
    exit 1
}
Write-Host "Install succeeded."

# Package name (update if your app package differs)
$package = 'com.example.ai3'

# Grant permissions (debug convenience)
Write-Host "Granting CAMERA and RECORD_AUDIO permissions..."
& $adb shell pm grant $package android.permission.CAMERA
& $adb shell pm grant $package android.permission.RECORD_AUDIO

# Launch app (try am start, fallback to monkey if necessary)
Write-Host "Launching the app..."
try {
    & $adb shell am start -n "$package/.MainActivity"
} catch {
    Write-Host "am start failed, trying monkey..."
    & $adb shell monkey -p $package -c android.intent.category.LAUNCHER 1
}

Write-Host "Tailing logcat for package $package (Ctrl+C to stop)..."
# Tail logcat; filter by package name
& $adb logcat | Select-String $package
