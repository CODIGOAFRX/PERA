# Prepara un fichero candidato sin escribir sobre .env ni conectar a la base de datos.
[CmdletBinding()]
param([string]$Source = (Join-Path $PSScriptRoot '..\infra\.env'))
$ErrorActionPreference = 'Stop'
$file = (Resolve-Path -LiteralPath $Source).Path
$target = Join-Path (Split-Path -Parent $file) '.env.upgrade'
$lines = @(Get-Content -LiteralPath $file -Encoding UTF8)
$values = @{}
foreach ($line in $lines) {
    if ($line -match '^\s*(#|$)') { continue }
    if ($line -notmatch '^([A-Z][A-Z0-9_]*)=(.*)$') { throw 'Formato no compatible. Revisa manualmente el .env.' }
    $name = $Matches[1]
    $value = $Matches[2].Trim()
    if ($values.ContainsKey($name)) { throw "Variable duplicada: $name" }
    $values[$name] = $value.Trim('"').Trim("'")
}
foreach ($name in 'POSTGRES_USER','POSTGRES_PASSWORD','PERA_JWT_SECRET','PERA_INTERNAL_SERVICE_KEY','PERA_LICENSE_HASH_PEPPER') {
    if (!$values[$name]) { throw "Falta $name. Recupera el valor efectivo del despliegue anterior." }
}
if (!$values['PERA_MAIL_ENCRYPTION_KEY']) {
    throw 'Recupera PERA_MAIL_ENCRYPTION_KEY. Si nunca se utilizo cifrado, crea una clave nueva de 32 bytes en Base64 en una copia del .env.'
}
$keys = @('PERA_MFA_KEY','DB_IDENTITY_PASSWORD','DB_MASTER_DATA_PASSWORD','DB_SALES_PASSWORD','DB_FINANCE_PASSWORD','DB_OPERATIONS_PASSWORD','DB_ACTIVITY_PASSWORD','DB_LICENSING_PASSWORD','DB_BACKUP_PASSWORD')
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $out = @($lines)
    foreach ($key in $keys + 'PERA_BOOTSTRAP_ADMIN_PASSWORD') {
        if ($values[$key]) {
            if ($key -ne 'PERA_BOOTSTRAP_ADMIN_PASSWORD' -or ($values[$key].Length -ge 15 -and [Text.Encoding]::UTF8.GetByteCount($values[$key]) -le 72)) { continue }
            Write-Warning 'Se sustituye solo la clave de alta inicial en el candidato. El usuario admin existente conserva su contrasena.'
        }
        $bytes = New-Object byte[] 32
        $rng.GetBytes($bytes)
        $out = @($out | Where-Object { !$_.StartsWith("$key=") })
        $out += "$key=$([Convert]::ToBase64String($bytes))"
    }
    $stream = [IO.File]::Open($target, 'CreateNew', 'Write', 'None')
    try {
        $raw = [Text.Encoding]::UTF8.GetBytes(($out -join "`n") + "`n")
        $stream.Write($raw,0,$raw.Length)
    } finally { $stream.Dispose() }
} finally { $rng.Dispose() }
Write-Host 'Creado .env.upgrade junto al original. Protege ambos ficheros. Revisa las variables antes de usarlo.'
