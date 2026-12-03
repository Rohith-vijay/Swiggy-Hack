$root = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host "Starting Gate Windows Optimizer (:8001)..." -ForegroundColor Cyan
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\optimizer'; python -m uvicorn app.main:app --host 0.0.0.0 --port 8001"

Write-Host "Starting Gate Windows Spring Boot Backend (:8080)..." -ForegroundColor Cyan
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\backend'; if (!(Test-Path 'target\gate-windows-backend-1.0.0.jar')) { mvn -DskipTests package }; java -jar target\gate-windows-backend-1.0.0.jar"

Write-Host "Starting Gate Windows React Frontend (:5173)..." -ForegroundColor Cyan
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\frontend'; npm run dev"

Write-Host "All services launched! Open http://localhost:5173" -ForegroundColor Green
