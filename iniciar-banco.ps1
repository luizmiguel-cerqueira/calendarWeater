$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if (-not (Test-Path -LiteralPath '.env')) {
        $gerador = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try {
            $bytes = New-Object byte[] 32
            $gerador.GetBytes($bytes)
            $senha = [Convert]::ToBase64String($bytes)
            $gerador.GetBytes($bytes)
            $chave = [Convert]::ToBase64String($bytes)
            @(
                "POSTGRES_PASSWORD=$senha"
                'spring.datasource.url=jdbc:postgresql://127.0.0.1:5433/CalendarWeather'
                'spring.datasource.username=calendario'
                'spring.datasource.password=${POSTGRES_PASSWORD}'
                "calendario.jwt.chave=$chave"
            ) | Out-File -FilePath '.env' -Encoding ascii -NoClobber
        } finally {
            $gerador.Dispose()
        }
    }
    docker compose up -d --wait postgres
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao iniciar o PostgreSQL.' }
} finally {
    Pop-Location
}
