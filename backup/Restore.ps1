param(
    [Parameter(Mandatory)][string]$Archive,
    [ValidatePattern('^monitor_restore(_[a-z0-9_]{1,35})?$')][string]$Target = 'monitor_restore',
    [Parameter(Mandatory)][string]$PassFile,
    [string]$Admin = 'postgres',
    [int]$Port = 55471,
    [string]$PgBin = "$env:ProgramFiles\PostgreSQL\18\bin"
)
$ErrorActionPreference = 'Stop'
$source = Get-Item -LiteralPath $Archive
$expected = @(Get-Content -LiteralPath "$($source.FullName).check" -Encoding ASCII)
if ($expected.Count -lt 7 -or (Get-FileHash -LiteralPath $source.FullName -Algorithm SHA256).Hash -ne $expected[0]) {
    throw 'Archive or checksums are incorrect'
}
$pass = (Resolve-Path -LiteralPath $PassFile).ProviderPath
$previousFile = $env:PGPASSFILE
$previousPassword = $env:PGPASSWORD
$previousSSL = $env:PGSSLMODE
$connection = @('-w', '-h', '127.0.0.1', '-p', "$Port", '-U', $Admin)
Push-Location -LiteralPath $source.DirectoryName
try {
    $env:PGPASSFILE = $pass
    $env:PGPASSWORD = $null
    $env:PGSSLMODE = 'require'
    & "$PgBin\createdb.exe" @connection --maintenance-db=postgres --template=template0 $Target
    if ($LASTEXITCODE -ne 0) { throw 'Creating the test database failed' }
    & "$PgBin\pg_restore.exe" @connection --single-transaction -d $Target $source.Name
    if ($LASTEXITCODE -ne 0) { throw 'Restoring the archive failed' }
    $actual = @(Get-Content -LiteralPath "$PSScriptRoot\Snapshot.sql" |
        & "$PgBin\psql.exe" @connection -d $Target -X -qAt -v ON_ERROR_STOP=1 -v archive=0 -f -)
    if ($LASTEXITCODE -ne 0 -or ($actual -join "`n") -cne ($expected[1..($expected.Count - 1)] -join "`n")) {
        throw 'Restored rows differ from the backup snapshot'
    }
    $check = @'
SELECT count(*) FROM (
    SELECT 1 FROM public.monitor__check c
        LEFT JOIN public.application__config a ON a.id = c.application_id WHERE a.id IS NULL
    UNION ALL
    SELECT 1 FROM public.access__role r
        LEFT JOIN public.access__user u ON u.username = r.username WHERE u.username IS NULL
    UNION ALL
    SELECT 1 FROM pg_catalog.pg_constraint
        WHERE connamespace = 'public'::regnamespace AND NOT convalidated
) violations;
'@ | & "$PgBin\psql.exe" @connection -d $Target -X -qAt -v ON_ERROR_STOP=1 -f -
    if ($LASTEXITCODE -ne 0 -or $check -ne '0') { throw 'Integrity check failed' }
    Write-Output "Archive $($source.Name) SHA256 OK"
    foreach ($row in $actual) {
        $table, $count, $digest = $row.Split('|')
        Write-Output "$table rows=$count SHA256 OK"
    }
    Write-Output "RESTORE SUCCESS database=$Target violations=$check"
} finally {
    $env:PGPASSFILE = $previousFile
    $env:PGPASSWORD = $previousPassword
    $env:PGSSLMODE = $previousSSL
    Pop-Location
}
