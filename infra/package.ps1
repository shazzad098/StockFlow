# Assemble a local classroom archive from committed files and an already verified jar.
[CmdletBinding()]
param([string]$Revision='HEAD')
$ErrorActionPreference='Stop'
Push-Location (Split-Path $PSScriptRoot)
try {
  $rev=git rev-parse --verify "$Revision^{commit}"
  if($LASTEXITCODE){throw 'Unknown revision'}
  $id=$rev.Substring(0,8)
  $folder=New-Item -ItemType Directory -Force -Path 'dist'
  $output=Join-Path $folder.FullName "StockFlow-P0-$id.zip"
  $jar=(Resolve-Path 'backend/target/stockflow-0.1.0-SNAPSHOT.jar').Path
  $required=@('README.md','AGENTS.md','API.md','DATABASE.md','ARCHITECTURE.md','DESIGN.md','TASKS.md',
      'StockFlow-PRD.md','.env.example','frontend/package-lock.json','frontend/walkthrough.mjs','backend/mvnw',
      'backend/mvnw.cmd','docs/StockFlow.webm','docs/openapi.json','docs/foundation.md','docs/submission.md',
      'docs/evidence/classroom.json','docs/evidence/SF-41.txt','docs/evidence/SF-42.txt','infra/classroom.ps1')
  if(Test-Path $output){throw "Archive already exists at $output"}
  git archive --format=zip --output=$output $rev
  if($LASTEXITCODE){throw 'Source archive failed'}
  $archive=[IO.Compression.ZipFile]::Open($output,'Update')
  try {
    [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,$jar,'StockFlow.jar','NoCompression')
  } finally {$archive.Dispose()}
  $archive=[IO.Compression.ZipFile]::OpenRead($output)
  try {
    foreach($name in $required){
      if(!$archive.GetEntry($name).Length){throw "Missing $name"}
    }
    $files=$archive.Entries.FullName
    if(($files -match '^backend/src/main/resources/db/migration/V00[1-5]').Count -ne 5){throw 'Migration count mismatch'}
    if($files -match '(^|/)(\.tools|storage|target|node_modules|\.git)/|\.key$|(^|/)\.env$'){throw 'Local files in archive'}
    $stream=$archive.GetEntry('StockFlow.jar').Open()
    try {$digest=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($stream))}finally{$stream.Dispose()}
    if($digest -ne (Get-FileHash $jar).Hash){throw 'Jar digest mismatch'}
    Write-Output "Revision $rev. Verified $($archive.Entries.Count) entries, V001 through V005 and jar digest."
    Write-Output "Jar SHA256 $digest"
  } finally {$archive.Dispose()}
  $app=[IO.Compression.ZipFile]::OpenRead($jar)
  try {
    foreach($name in 'static/index.html','bd/edu/seu/stockflow/platform/demo/Classroom.class'){
      if(!$app.GetEntry("BOOT-INF/classes/$name").Length){throw "Jar missing $name"}
    }
    if($app.Entries.FullName -match 'CheckoutBenchmark|RestoreIT.class|HttpIT\$Probe'){throw 'Test code in app'}
  }finally{$app.Dispose()}
  $hash=(Get-FileHash $output).Hash
  "$hash  $(Split-Path $output -Leaf)"|Set-Content "$output.sha256" -Encoding ascii
  Write-Output "$output SHA256 $hash"
}finally{Pop-Location}
