param([switch]$InstallSdk)
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
$versions=Get-Content -LiteralPath "$projectRoot/evidence/versions.json" -Raw | ConvertFrom-Json
$env:JAVA_HOME='C:/Program Files/Eclipse Adoptium/jdk-21.0.2.13-hotspot'
$env:ANDROID_HOME="$projectRoot/.toolchain/sdk"
$env:GRADLE_USER_HOME="$projectRoot/.toolchain/gradle-home"
$env:ANDROID_USER_HOME="$projectRoot/.toolchain/android-user"
$env:PATH="$env:JAVA_HOME/bin;$env:PATH"
if($InstallSdk){
    $manager="$env:ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager.bat"
    $answers=('y' + [Environment]::NewLine)*100
    $answers | & $manager --sdk_root=$env:ANDROID_HOME --licenses
    if($LASTEXITCODE -ne 0){throw 'SDK license operation failed'}
    python tools/install_sdk.py
    if($LASTEXITCODE -ne 0){throw 'SDK package installation failed'}
}
$sdkPath=$env:ANDROID_HOME.Replace('\','/').Replace(':','\:')
Set-Content -LiteralPath local.properties -Value "sdk.dir=$sdkPath"
if(-not(Test-Path -LiteralPath "$projectRoot/private-signing/private-test.jks")){
    New-Item -ItemType Directory -Path "$projectRoot/private-signing" -Force | Out-Null
    $signingBytes=New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($signingBytes)
    $signingPassword=[Convert]::ToBase64String($signingBytes)
    [IO.File]::WriteAllText("$projectRoot/private-signing/password.txt",$signingPassword)
    [IO.File]::WriteAllText("$projectRoot/private-signing/signing.properties","password=$signingPassword")
    & "$env:JAVA_HOME/bin/keytool.exe" -genkeypair -keystore "$projectRoot/private-signing/private-test.jks" -storetype JKS -alias private-test -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Smooth Prime Private Test,O=Private Development' -storepass:file "$projectRoot/private-signing/password.txt" -keypass:file "$projectRoot/private-signing/password.txt" -noprompt
    if($LASTEXITCODE -ne 0){throw 'Private signing key generation failed'}
}
& "$projectRoot/.toolchain/gradle-$($versions.gradle)/bin/gradle.bat" --no-daemon --console=plain assembleDebug assembleDebugAndroidTest assembleRelease lintDebug lintRelease
if($LASTEXITCODE -ne 0){throw 'Android build failed'}
