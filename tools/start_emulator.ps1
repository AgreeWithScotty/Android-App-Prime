$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$fileSystem=New-Object -ComObject Scripting.FileSystemObject
$shortRoot=$fileSystem.GetFolder($projectRoot).ShortPath
$env:ANDROID_HOME="$shortRoot/.toolchain/sdk"
$env:ANDROID_AVD_HOME="$shortRoot/.toolchain/avd"
$env:ANDROID_USER_HOME="$shortRoot/.toolchain/android-user"
$emulator="$env:ANDROID_HOME/emulator/emulator.exe"
$process=Start-Process -FilePath $emulator -ArgumentList '-avd','SmoothPrimeTV','-no-window','-no-audio','-no-boot-anim','-no-snapshot','-gpu','swiftshader','-port','5580' -WindowStyle Hidden -PassThru -RedirectStandardOutput "$projectRoot/evidence/emulator-stdout.txt" -RedirectStandardError "$projectRoot/evidence/emulator-stderr.txt"
Set-Content -LiteralPath "$projectRoot/evidence/emulator-pid.txt" -Value $process.Id
Write-Output "Started private TV emulator PID $($process.Id) on emulator-5580"
