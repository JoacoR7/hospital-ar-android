param([switch]$Install)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $env:GRADLE_USER_HOME = Join-Path $PSScriptRoot '.gradle-user-home'
    if (-not $env:ANDROID_HOME) {
        $androidSdkCandidate = Join-Path $env:LOCALAPPDATA 'Android/Sdk'
        if (Test-Path -LiteralPath $androidSdkCandidate) { $env:ANDROID_HOME = $androidSdkCandidate }
    }
    if (-not $env:ANDROID_HOME) { throw 'Configurá ANDROID_HOME con la ruta del SDK de Android.' }
    & ./gradlew.bat --no-daemon :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
    if ($LASTEXITCODE -ne 0) { throw 'La compilación o las verificaciones fallaron.' }
    New-Item -ItemType Directory -Path 'Builds' -Force | Out-Null
    Copy-Item -LiteralPath 'app/build/outputs/apk/debug/app-debug.apk' -Destination 'Builds/HospitalAR-Kotlin.apk' -Force
    Write-Output "APK: $(Join-Path $PSScriptRoot 'Builds/HospitalAR-Kotlin.apk')"
    if ($Install) {
        & (Join-Path $env:ANDROID_HOME 'platform-tools/adb.exe') install -r 'Builds/HospitalAR-Kotlin.apk'
        if ($LASTEXITCODE -ne 0) { throw 'No se pudo instalar. Conectá un celular con depuración USB autorizada.' }
    }
} finally { Pop-Location }
