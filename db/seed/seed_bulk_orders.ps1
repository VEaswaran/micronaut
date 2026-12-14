param(
    [int]$TotalOrders = 500000,
    [int]$BatchSize = 1000,
    [int]$StartOrder = 1,
    [string]$Database = 'order'
)

$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..\..')
$compose = Join-Path $root 'compose.cockroach.yml'
$template = Get-Content -Raw -Path (Join-Path $PSScriptRoot 'seed_bulk_orders.sql')
$started = Get-Date

for ($lo = $StartOrder; $lo -le $TotalOrders; $lo += $BatchSize) {
    $hi = [Math]::Min($lo + $BatchSize - 1, $TotalOrders)
    $sql = $template.Replace('{{LO}}', [string]$lo).Replace('{{HI}}', [string]$hi)
    $sql | docker compose -f $compose exec -T cockroach ./cockroach sql --insecure --database=$Database
    if ($LASTEXITCODE -ne 0) {
        throw "Batch $lo-$hi failed (exit $LASTEXITCODE). Re-run with -StartOrder $lo; loaded rows are skipped by ON CONFLICT."
    }
    Write-Host ("Orders {0}-{1} loaded after {2:N0}s" -f $lo, $hi, ((Get-Date) - $started).TotalSeconds)
}
