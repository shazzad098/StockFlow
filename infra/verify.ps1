# Run from a clean checkout with JDK 21, Node, PowerShell 7 and test PostgreSQL.
[CmdletBinding()]
param([ValidateSet('all','server','client')][string]$Part='all')
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot
$evidence=Join-Path $root '.tools/checks'
New-Item -ItemType Directory -Force -Path $evidence | Out-Null

function Invoke-StockFlowCheck([string]$Name,[string]$Program,[string[]]$Arguments) {
    $output=Join-Path $evidence "$Name.txt"
    & $Program @Arguments *> $output
    if ($LASTEXITCODE -ne 0) { throw "$Name failed. Review $output locally before sharing." }
    Write-Output "PASS $Name"
}

if ($Part -ne 'client') {
    Push-Location "$root/backend"
    try {
        $wrapper=if ($IsWindows) {'.\mvnw.cmd'} else {'./mvnw'}
        Invoke-StockFlowCheck java $wrapper @('-version')
        Invoke-StockFlowCheck maven $wrapper @('-B','-ntp','verify')
        Invoke-StockFlowCheck dependencies $wrapper @('-B','-ntp','dependency:tree')
    } finally { Pop-Location }
}
if ($Part -ne 'server') {
    Push-Location "$root/frontend"
    try {
        $npm=if ($IsWindows) {'npm.cmd'} else {'npm'}
        Invoke-StockFlowCheck node node @('--version')
        Invoke-StockFlowCheck npm $npm @('--version')
        Invoke-StockFlowCheck install $npm @('ci','--no-audit','--no-fund','--prefer-offline')
        Invoke-StockFlowCheck packages $npm @('ls','--depth=0')
        foreach($task in 'lint','typecheck','test:ci','build','test:browser'){
            Invoke-StockFlowCheck ($task.Replace(':','-')) $npm @('run',$task)
        }
    } finally { Pop-Location }
}
