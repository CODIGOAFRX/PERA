# Crea secretos independientes solo para una instalacion Docker nueva.
[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$infra = Join-Path $PSScriptRoot '..\infra'
$target = Join-Path $infra '.env'
$lines = Get-Content -LiteralPath (Join-Path $infra '.env.example')
$random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $content = foreach ($line in $lines) {
        if ($line -match '^(POSTGRES_PASSWORD|DB_[A-Z_]+_PASSWORD|PERA_MFA_KEY|PERA_JWT_SECRET|PERA_INTERNAL_SERVICE_KEY|PERA_BOOTSTRAP_ADMIN_PASSWORD|PERA_LICENSE_HASH_PEPPER|PERA_MAIL_ENCRYPTION_KEY)=$') {
            $bytes = New-Object byte[] 32
            $random.GetBytes($bytes)
            $line + [Convert]::ToBase64String($bytes)
        } else { $line }
    }
    $stream = [System.IO.File]::Open($target, [System.IO.FileMode]::CreateNew, [System.IO.FileAccess]::Write, [System.IO.FileShare]::None)
    try {
        $data = [System.Text.Encoding]::UTF8.GetBytes(($content -join "`n") + "`n")
        $stream.Write($data, 0, $data.Length)
    } finally { $stream.Dispose() }
} finally { $random.Dispose() }
Write-Host 'Creado infra/.env. Restringe su acceso y guarda una copia protegida antes de iniciar Docker.'
