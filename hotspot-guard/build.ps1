param(
 [string]$Sdk=$env:ANDROID_HOME,
 [string]$Jdk=$env:JAVA_HOME,
 [string]$Out=(Join-Path $PSScriptRoot 'build')
)
$ErrorActionPreference='Stop'
if (-not $Sdk -or -not $Jdk) {throw 'Set -Sdk and -Jdk, e.g. -Sdk F:\Android\sdk -Jdk "C:\Program Files\Java\jdk-19"'}
$bt=Join-Path $Sdk 'build-tools\35.0.1'
$android=Join-Path $Sdk 'platforms\android-35\android.jar'
function Invoke-CheckedTool {param([string]$Tool,[string[]]$Arguments) & $Tool @Arguments; if($LASTEXITCODE -ne 0){throw "Failed: $Tool ($LASTEXITCODE)"}}
New-Item -ItemType Directory -Force -Path $Out | Out-Null
$Out=(Resolve-Path -LiteralPath $Out).Path
$stage=Join-Path $Out ('run-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path "$stage\classes","$stage\dex","$stage\tests" -Force | Out-Null
Push-Location $PSScriptRoot
try{
 Invoke-CheckedTool "$Jdk\bin\javac.exe" @('-encoding','UTF-8','-d',"$stage\tests",'src\Policy.java','tests\TestPolicy.java')
 Invoke-CheckedTool "$Jdk\bin\java.exe" @('-cp',"$stage\tests",'cn.local.hotspotguard.TestPolicy')
 Invoke-CheckedTool "$bt\aapt2.exe" @('compile','--dir','res','-o',"$stage\res.zip")
 Invoke-CheckedTool "$bt\aapt2.exe" @('link','--java',"$stage\generated",'-o',"$stage\raw.apk",'-I',$android,'--manifest','AndroidManifest.xml',"$stage\res.zip")
 $lib=@()
 $files=@(Get-ChildItem 'src' -Filter '*.java' | ForEach-Object {$_.FullName})
 Invoke-CheckedTool "$Jdk\bin\javac.exe" (@('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-bootclasspath',$android,'-classpath',"$bt\core-lambda-stubs.jar",'-d',"$stage\classes") + $files + @("$stage\generated\cn\local\hotspotguard\R.java"))
 Invoke-CheckedTool "$Jdk\bin\jar.exe" @('cf',"$stage\app.jar",'-C',"$stage\classes",'.')
 Invoke-CheckedTool "$Jdk\bin\java.exe" (@('-cp',"$bt\lib\d8.jar",'com.android.tools.r8.D8','--release','--min-api','31','--lib',$android,'--output',"$stage\dex","$stage\app.jar") + $lib)
 Invoke-CheckedTool "$Jdk\bin\jar.exe" @('uf',"$stage\raw.apk",'-C',"$stage\dex",'classes.dex')
 Invoke-CheckedTool "$bt\zipalign.exe" @('-f','4',"$stage\raw.apk","$stage\aligned.apk")
 $key="$Out\private.p12"; $pass="$Out\private.txt"
 if(!(Test-Path -LiteralPath $key)){
    $secret=[byte[]]::new(32)
    [Security.Cryptography.RandomNumberGenerator]::Fill($secret)
    [Convert]::ToBase64String($secret) | Set-Content -Path $pass -Encoding ascii
    Invoke-CheckedTool "$Jdk\bin\keytool.exe" @('-genkeypair','-keystore',$key,'-storetype','PKCS12','-storepass:file',$pass,'-keyalg','RSA','-keysize','3072','-validity','3650','-alias','pick','-dname','CN=Hotspot Guard')
 }
 Invoke-CheckedTool "$Jdk\bin\java.exe" @('-jar',"$bt\lib\apksigner.jar",'sign','--ks',$key,'--ks-pass',"file:$pass",'--v4-signing-enabled','false','--out',"$Out\HotspotGuard.apk","$stage\aligned.apk")
 Invoke-CheckedTool "$Jdk\bin\java.exe" @('-jar',"$bt\lib\apksigner.jar",'verify','--verbose',"$Out\HotspotGuard.apk")
 Get-FileHash -LiteralPath "$Out\HotspotGuard.apk" | Format-List
}finally{Pop-Location}
