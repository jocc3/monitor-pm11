param(
    [Parameter(Mandatory)][string]$Destination,
    [Parameter(Mandatory)][string]$PassFile,
    [int]$Port = 55471,
    [string]$PgBin = "$env:ProgramFiles\PostgreSQL\18\bin"
)
$ErrorActionPreference = 'Stop'
$start = [DateTimeOffset]::UtcNow
$timer = [Diagnostics.Stopwatch]::StartNew()
$file = 'monitor_pp11_' + $start.ToString('yyyyMMddTHHmmssfffZ') + '.dump'
$folder = [IO.Directory]::CreateDirectory($ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Destination)).FullName
$settings = @{
    PGUSER = 'pp_backup'
    PGDATABASE = 'monitor_pp11'
    PGHOST = '127.0.0.1'
    PGPORT = "$Port"
    PGCONNECT_TIMEOUT = '10'
    PGSSLMODE = 'require'
    PGPASSFILE = (Resolve-Path -LiteralPath $PassFile).ProviderPath
    PGPASSWORD = $null
    PM11_PG_BIN = (Resolve-Path -LiteralPath $PgBin).ProviderPath
    PM11_PART = "$file.part"
}
$previous = @{}
$state = 'FAILED'
$size = 0
$stage = 'pg_dump'
Push-Location -LiteralPath $folder
try {
    foreach ($key in $settings.Keys) {
        $previous[$key] = [Environment]::GetEnvironmentVariable($key)
        [Environment]::SetEnvironmentVariable($key, $settings[$key])
    }
    $psql = "$PgBin\psql.exe"
    try {
        $rows = @(Get-Content -LiteralPath "$PSScriptRoot\Snapshot.sql" | & $psql -X -w -qAt -v ON_ERROR_STOP=1 -v archive=1 -f -)
        if ($LASTEXITCODE -ne 0 -or $rows.Count -lt 6) { throw 'Snapshot failed' }
        $stage = 'archive_check'
        & "$PgBin\pg_restore.exe" --list "$file.part" | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Invalid archive' }
        $size = (Get-Item -LiteralPath "$file.part").Length
        $digest = (Get-FileHash -LiteralPath "$file.part" -Algorithm SHA256).Hash
        @($digest) + $rows | Set-Content -LiteralPath "$file.check" -Encoding ASCII
        Rename-Item -LiteralPath "$file.part" -NewName $file
        $state = 'SUCCESS'
        $stage = 'archive_checked'
    } catch {
        Write-Warning $_.Exception.Message
        if (Test-Path -LiteralPath "$file.part") { Remove-Item -LiteralPath "$file.part" }
    }
    $ms = $timer.ElapsedMilliseconds
    $stamp = $start.ToString('o')
    $entry = "$stamp $state $file bytes=$size ms=$ms stage=$stage"
    $entry | Add-Content -LiteralPath 'backup.log' -Encoding UTF8
    Write-Output $entry
    @'
INSERT INTO public.backup_log(started_at, status, size_bytes, duration_ms, file_name, detail)
VALUES (:'stamp', :'state', :bytes, :ms, :'file', :'stage');
'@ | & $psql -X -w -q -v ON_ERROR_STOP=1 -v "stamp=$stamp" -v "state=$state" -v "bytes=$size" -v "ms=$ms" -v "file=$file" -v "stage=$stage" -f -
    if ($LASTEXITCODE -ne 0) {
        "$stamp LOG_WRITE_FAILED $file" | Add-Content -LiteralPath 'backup.log' -Encoding UTF8
        throw 'Cannot write backup_log'
    }
    if ($state -ne 'SUCCESS') { throw "Backup failed at $stage" }
} finally {
    Pop-Location
    foreach ($key in $previous.Keys) {
        [Environment]::SetEnvironmentVariable($key, $previous[$key])
    }
}
