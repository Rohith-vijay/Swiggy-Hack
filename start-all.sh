#!/usr/bin/env bash
set -e

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"

cleanup() {
  echo ""
  echo "Stopping Gate Windows services..."
  kill $(jobs -p) 2>/dev/null || true
}
trap cleanup EXIT INT TERM

echo "=== 1. Starting Gate Windows Optimizer (:8001) ==="
cd "$ROOT_DIR/optimizer"
if [ ! -d ".venv" ]; then
  echo "Creating Python .venv and installing requirements..."
  python3 -m venv .venv
  .venv/bin/pip install --upgrade pip
  .venv/bin/pip install -r requirements.txt
fi
.venv/bin/python -m uvicorn app.main:app --host 127.0.0.1 --port 8001 --http h11 &

echo "=== 2. Starting Gate Windows Spring Boot Backend (:8080) ==="
cd "$ROOT_DIR/backend"
if [ ! -f "target/gate-windows-backend-1.0.0.jar" ]; then
  echo "Packaging Spring Boot JAR..."
  mvn -DskipTests package
fi
java -jar target/gate-windows-backend-1.0.0.jar &

echo "=== 3. Starting Gate Windows React Frontend (:5173) ==="
cd "$ROOT_DIR/frontend"
if [ ! -d "node_modules" ]; then
  echo "Installing frontend npm dependencies..."
  npm install
fi
npm run dev &

echo ""
echo "All services launched! Open http://localhost:5173 (Press Ctrl+C to stop all)"
wait
