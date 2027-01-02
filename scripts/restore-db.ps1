<#
.SYNOPSIS
    Restores a portfolio database backup (.sql) created by backup-db.ps1.

.DESCRIPTION
    WARNING: this OVERWRITES the current contents of the target database.
    Stop the app first. You will be asked to type RESTORE to confirm.

    Connection settings come from the same environment variables as the
    backup script: DB_NAME (default portfoliodb), DB_USER (default root),
    DB_PASSWORD (required), DB_HOST (default localhost), DB_PORT (3306).

    The database is created first if it does not exist, so this also works
    on a brand-new machine. To test a backup without touching real data,
    point DB_NAME at a scratch database for one run:
        $env:DB_NAME = 'portfoliodb_test'; .\scripts\restore-db.ps1 backups\<file>.sql

.PARAMETER BackupFile
    Path to the .sql dump to restore.

.EXAMPLE
    .\scripts\restore-db.ps1 backups\portfoliodb-20270101-020000.sql
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [string]$BackupFile
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path $BackupFile)) {
    throw "Backup file not found: $BackupFile"
}
$BackupFile = (Resolve-Path $BackupFile).Path

$dbName = if ($env:DB_NAME) { $env:DB_NAME } else { 'portfoliodb' }
$dbUser = if ($env:DB_USER) { $env:DB_USER } else { 'root' }
$dbHost = if ($env:DB_HOST) { $env:DB_HOST } else { 'localhost' }
$dbPort = if ($env:DB_PORT) { $env:DB_PORT } else { '3306' }

if (-not $env:DB_PASSWORD) {
    throw 'DB_PASSWORD environment variable is not set. Set it as a Windows user environment variable (see README.md) and try again.'
}

# Find the mysql client: PATH first, then the usual install locations.
$mysql = (Get-Command mysql.exe -ErrorAction SilentlyContinue).Source
if (-not $mysql) {
    $candidates = @(
        "$env:ProgramFiles\MySQL\MySQL Server *\bin\mysql.exe",
        "${env:ProgramFiles(x86)}\MySQL\MySQL Server *\bin\mysql.exe"
    )
    foreach ($pattern in $candidates) {
        $found = Get-ChildItem $pattern -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending | Select-Object -First 1
        if ($found) { $mysql = $found.FullName; break }
    }
}
if (-not $mysql) {
    throw 'mysql.exe not found on PATH or under Program Files\MySQL. Install MySQL Server (or add its bin folder to PATH) and try again.'
}

Write-Host ''
Write-Host "About to restore:" -ForegroundColor Yellow
Write-Host "  File:     $BackupFile"
Write-Host "  Database: $dbName on ${dbHost}:${dbPort} (user $dbUser)"
Write-Host '  This OVERWRITES the current contents of that database.'
Write-Host '  Make sure the portfolio app is stopped.'
$confirm = Read-Host 'Type RESTORE to continue'
if ($confirm -ne 'RESTORE') {
    Write-Host 'Cancelled. Nothing was changed.'
    return
}

$previousMysqlPwd = $env:MYSQL_PWD
$env:MYSQL_PWD = $env:DB_PASSWORD
try {
    # Create the database if this is a fresh machine.
    & $mysql --host=$dbHost --port=$dbPort --user=$dbUser `
        --execute="CREATE DATABASE IF NOT EXISTS ``$dbName``;"
    if ($LASTEXITCODE -ne 0) {
        throw "Could not create/access database $dbName (mysql exit code $LASTEXITCODE)."
    }

    # Feed the dump via redirected stdin. Start-Process keeps PowerShell
    # from re-encoding the file contents on the way through.
    $proc = Start-Process -FilePath $mysql `
        -ArgumentList "--host=$dbHost", "--port=$dbPort", "--user=$dbUser", $dbName `
        -RedirectStandardInput $BackupFile `
        -NoNewWindow -Wait -PassThru
    if ($proc.ExitCode -ne 0) {
        throw "Restore failed (mysql exit code $($proc.ExitCode)). The database may be partially restored -- fix the error and run the restore again."
    }
}
finally {
    $env:MYSQL_PWD = $previousMysqlPwd
}

Write-Host "Restore complete: $dbName now matches $BackupFile"
Write-Host 'Start the app and check your holdings/cash totals before trusting it.'
