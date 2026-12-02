[CmdletBinding()]
param([ValidateRange(10, 600)][int]$TempoDeEspera = 180)

$ErrorActionPreference = 'Stop'
$projeto = Split-Path -Parent $PSScriptRoot
$temp = (Resolve-Path -LiteralPath ([IO.Path]::GetTempPath())).ProviderPath
$contexto = Join-Path $temp ('vira-rua-compose-' + [Guid]::NewGuid().ToString('N'))

$arquivos = @(
    '.dockerignore', 'compose.yaml', 'package.json', 'package-lock.json', 'angular.json', 'tsconfig.json', 'shared',
    'backend/.dockerignore', 'backend/Dockerfile', 'backend/pom.xml', 'backend/src',
    'storefront/public', 'storefront/src', 'storefront/tsconfig.app.json',
    'admin/public', 'admin/src', 'admin/ngsw-config.json', 'admin/tsconfig.app.json',
    'infrastructure/admin.nginx.conf', 'infrastructure/frontend.Dockerfile'
)

try {
    New-Item -Path $contexto -ItemType Directory | Out-Null
    foreach ($arquivo in $arquivos) {
        $destino = Join-Path $contexto $arquivo
        New-Item -Path (Split-Path -Parent $destino) -ItemType Directory -Force | Out-Null
        Copy-Item -LiteralPath (Join-Path $projeto $arquivo) -Destination $destino -Recurse
    }

    $argumentos = @('compose', '--project-directory', $contexto)
    $envLocal = Join-Path $projeto '.env'
    if (Test-Path -LiteralPath $envLocal -PathType Leaf) {
        $argumentos += @('--env-file', $envLocal)
    }
    foreach ($servico in @('storefront', 'admin', 'backend')) {
        & docker @argumentos build $servico
        if ($LASTEXITCODE -ne 0) {
            throw "O build de $servico falhou (exit $LASTEXITCODE)."
        }
    }
    & docker @argumentos up -d --no-build --wait --wait-timeout $TempoDeEspera
    if ($LASTEXITCODE -ne 0) {
        throw "O Docker Compose falhou (exit $LASTEXITCODE)."
    }
}
finally {
    if (Test-Path -LiteralPath $contexto -PathType Container) {
        $alvo = Get-Item -LiteralPath $contexto
        if ($alvo.Parent.FullName -eq $temp -and $alvo.Name -match '^vira-rua-compose-[0-9a-f]{32}$' -and
            -not ($alvo.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
            Remove-Item -LiteralPath $alvo.FullName -Recurse -Force
        }
    }
}
