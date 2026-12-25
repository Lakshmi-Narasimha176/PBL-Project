$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$logDir = Join-Path $env:LOCALAPPDATA 'Temp\smartstock-runtime'
$dataDir = Join-Path $env:LOCALAPPDATA 'SmartStock\mysql-data'
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

function Test-Port([int] $port) {
    return $null -ne (Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue)
}

if (-not (Test-Port 3307)) {
    Start-Process -FilePath 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqld.exe' `
        -ArgumentList @('--datadir="' + $dataDir + '"', '--port=3307', '--bind-address=127.0.0.1', '--mysqlx=0', '--console') `
        -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $logDir 'mysql.out.log') `
        -RedirectStandardError (Join-Path $logDir 'mysql.err.log') | Out-Null
    Start-Sleep -Seconds 3
}

if (-not (Test-Port 8000)) {
    Start-Process -FilePath 'C:\Users\LIKITH RAJ R\AppData\Local\Programs\Python\Python313\python.exe' `
        -ArgumentList @('-m', 'uvicorn', 'app.main:app', '--host', '127.0.0.1', '--port', '8000') `
        -WorkingDirectory (Join-Path $root 'ai-service') `
        -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $logDir 'ai.out.log') `
        -RedirectStandardError (Join-Path $logDir 'ai.err.log') | Out-Null
}

if (-not (Test-Port 8081)) {
    $env:JAVA_HOME = 'C:\Program Files\Java\jdk-27'
    $env:DB_URL = 'jdbc:mysql://127.0.0.1:3307/smartstock?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
    $env:DB_USERNAME = 'smartstock_app'
    $env:DB_PASSWORD = 'smartstock_local'
    $jwtBytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($jwtBytes)
    $rng.Dispose()
    $env:SMARTSTOCK_JWT_SECRET = [Convert]::ToBase64String($jwtBytes)
    $env:SERVER_PORT = '8081'
    $env:AI_SERVICE_URL = 'http://127.0.0.1:8000'
    $env:FIREBASE_PROJECT_ID = 'smart-stock-2'
    Start-Process -FilePath 'C:\Users\LIKITH RAJ R\.maven\maven-3.9.15\bin\mvn.cmd' `
        -ArgumentList @('spring-boot:run') `
        -WorkingDirectory (Join-Path $root 'backend') `
        -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $logDir 'backend.out.log') `
        -RedirectStandardError (Join-Path $logDir 'backend.err.log') | Out-Null
}

if (-not (Test-Port 5173)) {
    $env:VITE_BACKEND_URL = 'http://127.0.0.1:8081'
    Start-Process -FilePath 'C:\Program Files\nodejs\npm.cmd' `
        -ArgumentList @('run', 'dev', '--', '--host', '0.0.0.0', '--port', '5173') `
        -WorkingDirectory (Join-Path $root 'frontend') `
        -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $logDir 'frontend.out.log') `
        -RedirectStandardError (Join-Path $logDir 'frontend.err.log') | Out-Null
}

Write-Host 'SmartStock is starting.'
Write-Host 'Open http://localhost:5173'
