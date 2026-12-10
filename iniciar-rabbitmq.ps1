# Sobe o RabbitMQ do modo de desenvolvimento (compose.rabbitmq.yaml) e grava as credenciais
# locais em back/.env (ignorado pelo Git). Uso: .\iniciar-rabbitmq.ps1
$ErrorActionPreference = 'Stop'
$configPath = Join-Path $PSScriptRoot 'back/.env'
if (!(Test-Path -LiteralPath $configPath)) {
    New-Item -ItemType File -Path $configPath | Out-Null
}
$existing = Get-Content -LiteralPath $configPath -ErrorAction SilentlyContinue
if (!($existing -match '^RABBITMQ_USER=')) { Add-Content -LiteralPath $configPath -Encoding ascii -Value 'RABBITMQ_USER=aurafit' }
if (!($existing -match '^RABBITMQ_PASSWORD=')) { Add-Content -LiteralPath $configPath -Encoding ascii -Value "RABBITMQ_PASSWORD=$([Guid]::NewGuid().ToString('N'))" }
docker compose --env-file $configPath -f (Join-Path $PSScriptRoot 'compose.rabbitmq.yaml') up -d
if ($LASTEXITCODE -ne 0) { throw 'Não foi possível iniciar o RabbitMQ. Verifique se o Docker Desktop está em execução.' }
Write-Host 'RabbitMQ iniciado. Painel: http://localhost:15672. Credenciais locais em back/.env (não versionar).'
