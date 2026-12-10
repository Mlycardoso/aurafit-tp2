# Aplica no Keycloak de desenvolvimento (compose.keycloak.yaml) o mesmo perfil de usuario da VPS:
# sobrenome opcional, primeiro nome obrigatorio (deploy/keycloak/user-profile.json).
# Sem isso, o cadastro pela loja falha no login logo apos criar a conta ("Account is not fully set up").
# Uso (uma vez, com o Keycloak de dev rodando): .\corrigir-perfil-keycloak.ps1
# Le as credenciais de back/.env (criadas por iniciar-keycloak.ps1) e nao as imprime.
$ErrorActionPreference = 'Stop'
$configPath = Join-Path $PSScriptRoot 'back/.env'
$perfil = Join-Path $PSScriptRoot 'deploy/keycloak/user-profile.json'
if (!(Test-Path -LiteralPath $configPath)) { throw 'back/.env nao encontrado. Execute iniciar-keycloak.ps1 primeiro.' }
if (!(Test-Path -LiteralPath $perfil)) { throw 'deploy/keycloak/user-profile.json nao encontrado.' }

function Read-EnvValue([string]$nome) {
    $linha = Get-Content -LiteralPath $configPath | Where-Object { $_ -match "^$nome=" } | Select-Object -First 1
    if (!$linha) { throw "$nome ausente em back/.env. Execute iniciar-keycloak.ps1 primeiro." }
    return $linha.Substring($nome.Length + 1).Trim().Trim('"')
}
$usuario = Read-EnvValue 'KEYCLOAK_BOOTSTRAP_USER'
$senha = Read-EnvValue 'KEYCLOAK_BOOTSTRAP_PASSWORD'
$realm = 'aurafit'
$linhaRealm = Get-Content -LiteralPath $configPath | Where-Object { $_ -match '^KEYCLOAK_REALM=' } | Select-Object -First 1
if ($linhaRealm) { $realm = $linhaRealm.Substring('KEYCLOAK_REALM='.Length).Trim().Trim('"') }

$compose = Join-Path $PSScriptRoot 'compose.keycloak.yaml'
$container = docker compose --env-file $configPath -f $compose ps -q keycloak
if ($LASTEXITCODE -ne 0 -or !$container) { throw 'Keycloak de desenvolvimento nao esta rodando. Execute iniciar-keycloak.ps1.' }

docker cp $perfil "${container}:/tmp/aurafit-user-profile.json" | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Nao foi possivel copiar o perfil para o contêiner.' }

# Credenciais so por variavel de ambiente do docker exec (nao aparecem na linha de comando do kcadm).
docker exec -e KU=$usuario -e KP=$senha -e REALM=$realm $container bash -c '
set -e
K=/opt/keycloak/bin/kcadm.sh
$K config credentials --server http://localhost:8080 --realm master --user "$KU" --password "$KP" --config /tmp/aurafit-kcadm.cfg >/dev/null
$K update users/profile -r "$REALM" -f /tmp/aurafit-user-profile.json --config /tmp/aurafit-kcadm.cfg
rm -f /tmp/aurafit-kcadm.cfg /tmp/aurafit-user-profile.json
'
if ($LASTEXITCODE -ne 0) { throw 'Falha ao aplicar o perfil de usuario no Keycloak de desenvolvimento.' }
Write-Host "Perfil de usuario do realm $realm atualizado: sobrenome opcional. Pode cadastrar clientes pela loja."
