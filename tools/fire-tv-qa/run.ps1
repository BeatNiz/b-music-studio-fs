$ErrorActionPreference='Stop'
Set-Location -LiteralPath (Resolve-Path (Join-Path $PSScriptRoot "../.."))
$env:JAVA_HOME=(Get-ChildItem "$env:USERPROFILE\.jdks" -Directory -Filter 'ms-17*' | Sort-Object Name -Descending | Select-Object -First 1).FullName
$env:PATH="$env:JAVA_HOME\bin;$env:PATH"
$sdk="$env:LOCALAPPDATA\Android\Sdk"
$bt="$sdk\build-tools\34.0.0"
$api="$sdk\platforms\android-36\android.jar"
function Run($exe,$argv){ & $exe @argv; if($LASTEXITCODE){throw "Error en $exe ($LASTEXITCODE)"} }

$q=(New-Item -Force -Type Directory '.build/tv-qa').FullName
$env:TEMP=$env:TMP=(New-Item -Force -Type Directory '.build/tmp').FullName
New-Item -Force -Type Directory "$q/classes","$q/dex" | Out-Null
Run javac @('--release','8','-encoding','UTF-8','-cp',($api+';.build/classes;.build/android-media/ort.jar;lib/mididriver/classes.jar'),'-d',"$q/classes","$PSScriptRoot/PanelTrial.java","$PSScriptRoot/TvControlsTrial.java")
Run jar @('cf',"$q/test.jar",'-C',"$q/classes",'.')
Run "$bt/d8.bat" @('--min-api','30','--lib',$api,'--classpath','.build/classes.jar','--output',"$q/dex","$q/test.jar")
Run "$bt/aapt.exe" @('package','-f','-M',"$PSScriptRoot/AndroidManifest.xml",'-I',$api,'-F',"$q/base.apk")
Push-Location "$q/dex"
try{Run "$bt/aapt.exe" @('add','../base.apk','classes.dex')}finally{Pop-Location}
Run "$bt/zipalign.exe" @('-f','4',"$q/base.apk","$q/aligned.apk")
$productionDir=Join-Path (Get-Location) 'firma-local'
if(Test-Path -LiteralPath $productionDir){
    $key=Join-Path $productionDir 'B-Music-Studio.p12'
    $secret=(Get-Content -LiteralPath (Join-Path $productionDir 'acceso.dpapi') -Raw).Trim() | ConvertTo-SecureString
    try {
        $env:BMS_RELEASE_PASS=[System.Net.NetworkCredential]::new('',$secret).Password
        Run "$bt\apksigner.bat" @('sign','--ks',$key,'--ks-key-alias','bmusic','--ks-pass','env:BMS_RELEASE_PASS','--v1-signing-enabled','true','--v4-signing-enabled','false','--out','.build/tv-qa/check.apk','.build/tv-qa/aligned.apk')
    } finally {Remove-Item Env:BMS_RELEASE_PASS -ErrorAction SilentlyContinue}
} else {
    Run "$bt\apksigner.bat" @('sign','--ks','.build/prototipo.jks','--ks-pass','pass:android','--v4-signing-enabled','false','--out',"$q/check.apk","$q/aligned.apk")
}


# This suite uses the disposable PC emulator BmsTv and a separate ADB server.
$adb="$sdk/platform-tools/adb.exe"
$target=@('-P','5047','-s','emulator-5574')
$avd=& $adb @target emu avd name
if($LASTEXITCODE -or $avd[0] -ne 'BmsTv'){throw 'Se necesita el emulador de pruebas BmsTv en el puerto 5574.'}
Run $adb ($target+@('install','-r','entrega/B-Music Studio TV.apk'))
Run $adb ($target+@('install','-r',"$q/check.apk"))
$trial=& $adb @target shell am instrument -w com.beatdocs.qa.firetv/com.beatdocs.bmusic.PanelTrial
$trial | Tee-Object -FilePath "$q/trial.txt"
if($LASTEXITCODE -or $trial -notcontains 'INSTRUMENTATION_CODE: -1'){throw 'Falló la prueba de motores y biblioteca'}
$env:PYTHONIOENCODING='utf-8'
Run python @("$PSScriptRoot/network_trial.py")
