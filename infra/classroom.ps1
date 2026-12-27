# Run from PowerShell 7.4 or later on Windows.
[CmdletBinding()]
param([switch]$WaitForStopFile)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot
$tools=Join-Path $root '.tools'
$pg=$env:STOCKFLOW_TEST_PG_BIN
if(!$pg){$pg=Join-Path $tools 'node_modules/@embedded-postgres/windows-x64/native/bin'}
$jdk=$env:JAVA_HOME
if(!$jdk){$jdk=(Get-ChildItem "$tools/jdk*" -Directory | Select-Object -First 1).FullName}
$jar=Join-Path $root 'StockFlow.jar'
if(!(Test-Path $jar)){$jar=Join-Path $root 'backend/target/stockflow-0.1.0-SNAPSHOT.jar'}
foreach($file in "$jdk/bin/java.exe","$pg/pg_ctl.exe","$pg/initdb.exe",$jar){
  if(!(Test-Path -LiteralPath $file)){ throw "Missing $file. See README.md." }
}
if(Get-NetTCPConnection -State Listen -LocalPort 8080,57577 -ErrorAction SilentlyContinue){
  throw 'Ports 8080 and 57577 must be free. No existing server was changed.'
}
if(Get-ChildItem Env: | Where-Object Name -Like 'SPRING_*'){throw 'Use a clean terminal without inherited Spring configuration.'}
$secret=if($WaitForStopFile){$env:STOCKFLOW_BOOTSTRAP_PASSWORD}else{Read-Host -MaskInput 'Choose a temporary classroom password'}
if($secret.Length -lt 8 -or [Text.Encoding]::UTF8.GetByteCount($secret) -gt 72 -or !$secret.Trim()){
  throw 'Choose a password of at least 8 characters and at most 72 UTF-8 bytes.'
}
$run=Join-Path $tools ('classroom-'+[guid]::NewGuid())
New-Item -ItemType Directory -Path $run -Force | Out-Null
$stop=Join-Path $run 'stop'
$pw=Join-Path $run 'pg-password'
$pgPassword=[guid]::NewGuid().ToString()
try {
  Set-Content -LiteralPath $pw -Value $pgPassword -Encoding ascii
  & "$pg/initdb.exe" -D "$run/data" -U sf_demo --encoding=UTF8 --locale=C --auth=scram-sha-256 "--pwfile=$pw" > "$run/setup.log"
  if($LASTEXITCODE){throw 'Database initialization failed'}
} finally {if(Test-Path $pw){Remove-Item -LiteralPath $pw}}
& "$pg/pg_ctl.exe" start -D "$run/data" -w -l "$run/db.log" -o '-h 127.0.0.1 -p 57577'
if($LASTEXITCODE){throw 'Could not start classroom database'}
$proc=$null
try {
  $appEnv=@{
    SPRING_DATASOURCE_URL='jdbc:postgresql://127.0.0.1:57577/postgres'
    SPRING_DATASOURCE_USERNAME='sf_demo'
    SPRING_DATASOURCE_PASSWORD=$pgPassword
    SPRING_PROFILES_ACTIVE='demo,classroom'
    SERVER_ADDRESS='127.0.0.1'
    SERVER_PORT='8080'
    STOCKFLOW_BOOTSTRAP_PASSWORD=$secret
    STORAGE_ROOT=(Join-Path $run 'storage')
  }
  $proc=Start-Process -FilePath "$jdk/bin/java.exe" -WorkingDirectory $run -Environment $appEnv -WindowStyle Hidden -ArgumentList '-XX:TieredStopAtLevel=1','-Xmx512m','-jar',('"' + $jar + '"') -RedirectStandardOutput "$run/app.log" -RedirectStandardError "$run/errors.log" -PassThru
  $deadline=(Get-Date).AddMinutes(4)
  do {
    if($proc.HasExited -or (Get-Date) -gt $deadline){throw "Startup failed. See $run/app.log"}
    Start-Sleep -Seconds 1
  }until(Select-String -Quiet -Path "$run/app.log" -Pattern 'SpringDocAppInitializer')
  Write-Host 'Open http://127.0.0.1:8080 and sign in as lead using your temporary password.'
  if($WaitForStopFile){
    Write-Host "Stop file $stop"
    while(!$proc.HasExited -and !(Test-Path $stop)){Start-Sleep -Seconds 1}
  }else{[void](Read-Host 'Press Enter to stop the classroom server')}
} finally {
  if($proc -and !$proc.HasExited){$proc.Kill();$proc.WaitForExit()}
  & "$pg/pg_ctl.exe" stop -D "$run/data" -m fast -w
}
