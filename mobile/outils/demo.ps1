# Lance la démo EduDrive : backend P1, émulateur, puis application.
# N'arrête aucun programme déjà ouvert. Fermer la fenêtre du backend pour l'arrêter.
$ErrorActionPreference = 'Stop'
$mobile = Split-Path $PSScriptRoot -Parent
$backend = Join-Path (Split-Path $mobile -Parent) 'backend'

# 8080 si le port est libre, sinon 8081 (Apache occupe parfois 8080).
$port = 8080
if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) { $port = 8081 }
if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
    throw "Le port $port est occupé. Fermez l'ancienne fenêtre du backend puis relancez."
}
$env:SERVER_PORT = $port
Write-Host "1/3 Backend P1 sur le port $port"
Start-Process cmd.exe -WorkingDirectory $backend -ArgumentList '/k', '.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=p1'

Write-Host '2/3 Émulateur pixel_flutter'
if (-not (adb devices | Select-String 'emulator-\d+\s+device')) {
    Start-Process emulator -ArgumentList '-avd', 'pixel_flutter', '-no-snapshot-load' -WindowStyle Minimized
}
$limite = (Get-Date).AddMinutes(4)
do {
    if ((Get-Date) -gt $limite) { throw "L'émulateur ne répond pas." }
    Start-Sleep -Seconds 2
    $pret = (adb devices | Select-String 'emulator-\d+\s+device') -and ((adb -e shell getprop sys.boot_completed) -eq '1')
} until ($pret)

Write-Host '3/3 Application'
Push-Location $mobile
flutter build apk --debug --target-platform android-x64 "--dart-define=API_URL=http://10.0.2.2:$port"
if ($LASTEXITCODE -ne 0) { throw 'La construction a échoué.' }
adb -e install -r build\app\outputs\flutter-apk\app-debug.apk
# Repart de réglages vides : une ancienne adresse gardée passerait avant celle-ci.
adb -e shell pm clear ma.ensmr.edudrive
adb -e shell am start -n ma.ensmr.edudrive/.MainActivity
Pop-Location
$limite = (Get-Date).AddMinutes(2)
while (-not (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue)) {
    if ((Get-Date) -gt $limite) { throw 'Le backend ne démarre pas : regardez sa fenêtre.' }
    Start-Sleep -Seconds 1
}
Write-Host 'Prêt. Comptes : eleve1@demo.test, eleve2@demo.test, moniteur2@demo.test. Mot de passe : DemoEdu!26'
Read-Host 'Entrée pour fermer cette fenêtre'
