$root = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host "Starting Swiggy Huddle Windows Optimizer (:8001)..." -ForegroundColor Cyan
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\optimizer'; python -m uvicorn app.main:app --host 127.0.0.1 --port 8001 --http h11"

# Java on Windows can fail with "Unable to establish loopback connection" when the temp path has spaces or non-English letters.
New-Item -ItemType Directory -Force "C:\Users\Public\jtmp" | Out-Null

if (-not (Test-Path "$root\frontend\node_modules")) {
    Write-Host "Installing frontend packages (first run only)..." -ForegroundColor Yellow
    npm --prefix "$root\frontend" install
}

Write-Host "Starting Swiggy Huddle Windows Spring Boot Backend (:8080)..." -ForegroundColor Cyan
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\backend'; mvn -q -DskipTests package; java '-Djdk.net.unixdomain.tmpdir=C:/Users/Public/jtmp' -jar target\gate-windows-backend-1.0.0.jar"

Write-Host "Starting Gate Windows React Frontend (:5173)..." -ForegroundColor Cyan
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\frontend'; npm run dev"

Write-Host "Launching. The backend takes a minute to build; then open http://localhost:5173" -ForegroundColor Green
