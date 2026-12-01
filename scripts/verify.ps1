$ErrorActionPreference = 'Stop'

function Require-Command([string]$Name) {
    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "Required command '$Name' was not found on PATH. Install prerequisites listed in README.md."
    }
}

Require-Command 'npm'
Require-Command 'mvn'
Require-Command 'python'

Push-Location (Join-Path $PSScriptRoot '..\frontend')
try { npm test; if ($LASTEXITCODE -ne 0) { throw 'Frontend tests failed.' }; npm run build; if ($LASTEXITCODE -ne 0) { throw 'Frontend build failed.' } }
finally { Pop-Location }

Push-Location (Join-Path $PSScriptRoot '..\backend')
try { mvn test; if ($LASTEXITCODE -ne 0) { throw 'Backend tests failed.' } }
finally { Pop-Location }

Push-Location (Join-Path $PSScriptRoot '..\ai-service')
try { python -m pytest; if ($LASTEXITCODE -ne 0) { throw 'AI service tests failed.' } }
finally { Pop-Location }

$checks = @(
    @{ Name = 'Frontend'; Url = 'http://127.0.0.1:5173/' },
    @{ Name = 'Backend'; Url = 'http://127.0.0.1:8080/api/v1/health' },
    @{ Name = 'AI service'; Url = 'http://127.0.0.1:8000/api/v1/health' }
)
foreach ($check in $checks) {
    $response = Invoke-WebRequest -Uri $check.Url -TimeoutSec 5
    if ($response.StatusCode -ne 200) { throw "$($check.Name) health check failed." }
    Write-Output "$($check.Name): HTTP $($response.StatusCode)"
}
