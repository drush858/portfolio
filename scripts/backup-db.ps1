<#
.SYNOPSIS
    Backs up the portfolio MySQL database to a timestamped .sql file.

.DESCRIPTION
    Uses mysqldump with --single-transaction (consistent snapshot of the
    InnoDB tables without locking the app out) and --result-file, so
    PowerShell never touches the dump bytes (redirecting mysqldump output
    through PowerShell can corrupt the file's encoding).

    Connection settings come from environment variables, the same names
    the app uses:
        DB_NAME      database name        (default: portfoliodb)
        DB_USER      MySQL user           (default: root)
        DB_PASSWORD  MySQL password       (required, no default)
        DB_HOST      MySQL host           (default: localhost)
        DB_PORT      MySQL port           (default: 3306)

    NOTE: environment variables set only in the STS launch configuration
    are NOT visible to this script or to Task Scheduler. Set them as
    Windows user environment variables (Settings -> search "environment
    variables") so every process sees them. See README.md.

.PARAMETER BackupDir
    Folder for the dump. Defaults to ..\backups next to this script.
    Point it somewhere that survives this disk (OneDrive, external drive,
    NAS) -- a backup on the same disk as the database is only half a backup:
        .\scripts\backup-db.ps1 -BackupDir "$env:USERPROFILE\OneDrive\portfolio-backups"

.PARAMETER Keep
    How many backups to retain; older ones are deleted. Default 14.

.EXAMPLE
    .\scripts\backup-db.ps1
    .\scripts\backup-db.ps1 -BackupDir D:\backups -Keep 30
#>
[CmdletBinding()]
param(
    [string]$BackupDir = (Join-Path $PSScriptRoot '..\backups'),
    [int]$Keep = 14
)

$ErrorActionPreference = 'Stop'

$dbName = if ($env:DB_NAME) { $env:DB_NAME } else { 'portfoliodb' }
$dbUser = if ($env:DB_USER) { $env:DB_USER } else { 'root' }
$dbHost = if ($env:DB_HOST) { $env:DB_HOST } else { 'localhost' }
$dbPort = if ($env:DB_PORT) { $env:DB_PORT } else { '3306' }

if (-not $env:DB_PASSWORD) {
    throw 'DB_PASSWORD environment variable is not set. Set it as a Windows user environment variable (see README.md) and try again.'
}

# Find mysqldump: PATH first, then the usual MySQL install locations.
$mysqldump = (Get-Command mysqldump.exe -ErrorAction SilentlyContinue).Source
if (-not $mysqldump) {
    $candidates = @(
        "$env:ProgramFiles\MySQL\MySQL Server *\bin\mysqldump.exe",
        "${env:ProgramFiles(x86)}\MySQL\MySQL Server *\bin\mysqldump.exe"
    )
    foreach ($pattern in $candidates) {
        $found = Get-ChildItem $pattern -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending | Select-Object -First 1
        if ($found) { $mysqldump = $found.FullName; break }
    }
}
if (-not $mysqldump) {
    throw 'mysqldump.exe not found on PATH or under Program Files\MySQL. Install MySQL Server (or add its bin folder to PATH) and try again.'
}

if (-not (Test-Path $BackupDir)) {
    New-Item -ItemType Directory -Path $BackupDir | Out-Null
}
$BackupDir = (Resolve-Path $BackupDir).Path

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$outFile = Join-Path $BackupDir "$dbName-$stamp.sql"

# Pass the password via MYSQL_PWD so it never appears on the command line
# (where any process listing could read it). Restored afterwards.
$previousMysqlPwd = $env:MYSQL_PWD
$env:MYSQL_PWD = $env:DB_PASSWORD
try {
    & $mysqldump `
        --host=$dbHost `
        --port=$dbPort `
        --user=$dbUser `
        --single-transaction `
        --routines `
        --triggers `
        --hex-blob `
        --set-gtid-purged=OFF `
        --result-file=$outFile `
        $dbName
    if ($LASTEXITCODE -ne 0) {
        throw "mysqldump failed with exit code $LASTEXITCODE. No usable backup was written."
    }
}
finally {
    $env:MYSQL_PWD = $previousMysqlPwd
}

$size = (Get-Item $outFile).Length
if ($size -eq 0) {
    throw "Backup file $outFile is empty -- something went wrong."
}
Write-Host "Backup written: $outFile ($([math]::Round($size / 1KB, 1)) KB)"

# Prune old backups, keeping the newest $Keep.
$old = Get-ChildItem $BackupDir -Filter "$dbName-*.sql" |
    Sort-Object LastWriteTime -Descending |
    Select-Object -Skip $Keep
foreach ($file in $old) {
    Remove-Item $file.FullName
    Write-Host "Pruned old backup: $($file.Name)"
}
