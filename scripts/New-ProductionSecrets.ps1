param(
  [Parameter(Mandatory=$true)][ValidatePattern('^https://[^/]+$')][string]$CorsOrigin,
  [string]$OutputPath = 'ops/secrets/.env.production'
)
$ErrorActionPreference = 'Stop'
$repo = Resolve-Path (Join-Path $PSScriptRoot '..')
$target = [IO.Path]::GetFullPath((Join-Path $repo $OutputPath))
$parent = Split-Path $target -Parent
New-Item -ItemType Directory -Force -Path $parent | Out-Null
function New-Secret([int]$Bytes) {
  $buffer = New-Object byte[] $Bytes
  $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
  try { $rng.GetBytes($buffer) } finally { $rng.Dispose() }
  [Convert]::ToBase64String($buffer)
}
function New-Password([int]$Bytes) { (New-Secret $Bytes).TrimEnd('=') }
$lines = @(
  'DB_URL=jdbc:mysql://mysql:3306/smartstock?useSSL=true&requireSSL=true&serverTimezone=UTC',
  'DB_USERNAME=smartstock_app',
  "DB_PASSWORD=$(New-Password 32)",
  'FLYWAY_DB_USERNAME=smartstock_migrator',
  "FLYWAY_DB_PASSWORD=$(New-Password 32)",
  "SMARTSTOCK_JWT_SECRET=$(New-Secret 32)",
  "INVOICE_ENCRYPTION_KEY=$(New-Secret 32)",
  "SMARTSTOCK_CORS_ALLOWED_ORIGINS=$CorsOrigin",
  'AI_SERVICE_URL=http://ai-service:8000',
  'AI_REQUEST_TIMEOUT=8s',
  'INVOICE_STORAGE_DIRECTORY=/var/lib/smartstock/invoices',
  'SERVER_ADDRESS=0.0.0.0'
)
[IO.File]::WriteAllLines($target, $lines, [Text.UTF8Encoding]::new($false))
$acl = & icacls $target /inheritance:r /grant:r "$($env:USERNAME):(R,W)"
if ($LASTEXITCODE -ne 0) { throw "Could not protect $target`n$acl" }
Write-Output "Generated protected production environment at $target"
