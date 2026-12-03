# Gate Windows — AI-Powered Campus Delivery Coordination Platform
**Swiggy Food for Thought 2.0 (2026–27)**

> An intelligent coordination layer proposing a more efficient way to deliver **independent** food orders to restricted college campuses, demonstrated around KL University (Vaddeswaram).

---

## 1. System Architecture

```mermaid
flowchart LR
    U[Student Mobile UI & Ops / Business Dashboards\nReact + Vite + Tailwind + Leaflet :5173]
    B[Spring Boot 3.4 / Java 21 Backend\nREST API + H2/MySQL8 + MCP Service :8080]
    O[Python FastAPI + Google OR-Tools\nVRPTW Optimizer + NetworkX :8001]
    M[Swiggy Food MCP Server\nPOST https://mcp.swiggy.com/food\nOAuth 2.1 PKCE]

    U -->|/api/*| B
    B -->|POST /optimize| O
    B -->|JSON-RPC 2.0 Streamable HTTP| M
```

### Core Components
1. **Student Experience (`frontend/`)**: Mobile-first food discovery, restaurant menus, ASAP vs Gate Windows mode comparison, campus gate & curfew selection, 15-min window selection with live compatibility count, explicit confirmation guard, order tracking, and simulated gate notifications.
2. **Gate Windows VRPTW Optimization Service (`optimizer/`)**: Python FastAPI + **Google OR-Tools (`pywrapcp.RoutingModel`)** + NetworkX + deterministic fallback heuristic. Balances travel time, road distance, rider wait time, window lateness, rider capacity, and maximum corridor detour.
3. **Backend & Dedicated MCP Adapter (`backend/`)**: Spring Boot (Java 21) + JPA/Hibernate (H2 MySQL-mode default for zero-config startup + `mysql` profile for MySQL 8.0) + isolated `SwiggyOAuthService` / `SwiggyMcpClient` / `SwiggyFoodService`.
4. **Operations & Business Impact Dashboards**: Live interactive route map, stop-by-stop batch inspection, edge-case stress testers, editable campus unit-economics model with Low/Base/High scenarios, and transparent separation of actual session metrics vs illustrative assumptions.

---

## 2. Real Swiggy MCP Integrations vs Simulated Capabilities

Inspected directly from `https://mcp.swiggy.com/builders/docs/` and verified against `POST https://mcp.swiggy.com/food` (returns `401 Unauthorized` with OAuth 2.1 PKCE `www-authenticate` challenge when unauthenticated):

| Capability | Status | Details |
| --- | --- | --- |
| `get_addresses`, `create_address` | **Real Swiggy MCP** | Authenticated OAuth 2.1 PKCE (`S256`) + RFC 7591 DCR |
| `search_restaurants`, `get_restaurant_menu`, `search_menu` | **Real Swiggy MCP** (with Demo Fallback) | Uses live `structuredContent` when connected; clearly-badged KL Demo catalog otherwise |
| `update_food_cart`, `get_food_cart`, `flush_food_cart` | **Real Swiggy MCP** | Single-restaurant Swiggy cart (₹1,000 v1 cap) |
| `fetch_food_coupons`, `apply_food_coupon`, `get_payment_options` | **Real Swiggy MCP** | COD-valid coupons & UPI/Cash payment options |
| `place_food_order`, `confirm_order`, `track_food_order` | **Real Swiggy MCP** | Guarded by mandatory explicit `userConfirmed === true` check |
| Scheduled 15-min Delivery Windows | **Simulated Prototype** | Swiggy MCP only supports immediate ASAP checkout |
| Cross-User Order Pooling & Compatibility | **Simulated Prototype** | Swiggy MCP carts/orders are single-user |
| OR-Tools VRPTW Multi-Order Routing & Batch Splits | **Simulated Prototype** | Swiggy MCP does not expose dispatch or routing control |
| Rider Fleet Capacity, GPS & Gate Arrival Alerts | **Simulated Prototype** | Swiggy MCP does not expose rider availability or fleet telemetry |

---

## 3. Setup & Execution

### Prerequisites
- Java 21 + Maven 3.9+
- Python 3.11+ (`fastapi`, `uvicorn`, `ortools`, `networkx`, `httpx`, `pydantic`, `pytest`)
- Node.js 20+ & npm
- Optional: MySQL 8.0 (`backend/src/main/resources/db/mysql-schema.sql` & `mysql-seed.sql`)

### Quick Start (All Services)
From the project root:
```powershell
# 1. Start Python OR-Tools VRPTW Optimizer (:8001)
cd optimizer
uvicorn app.main:app --host 0.0.0.0 --port 8001

# 2. Start Spring Boot Backend (:8080)
cd backend
mvn -DskipTests package
java -jar target/gate-windows-backend-1.0.0.jar
# Or with MySQL 8.0:
# java -jar target/gate-windows-backend-1.0.0.jar --spring.profiles.active=mysql --MYSQL_USER=root --MYSQL_PASSWORD=<password>

# 3. Start React Frontend (:5173)
cd frontend
npm run dev
```
Or run `.\start-all.ps1` from PowerShell to launch all three in separate windows.

### Running Tests
```powershell
# Optimizer unit & edge-case tests (OR-Tools + Fallback)
cd optimizer && python -m pytest -v

# Backend unit & integration tests
cd backend && mvn test

# Frontend production build check
cd frontend && npm run build
```

---

## 4. Known Limitations & Future Production Requirements
1. **Swiggy Dispatch Integration**: Production rollout requires Swiggy internal dispatch APIs for multi-pickup batch injection, dynamic rider capacity telemetry, and delayed-release kitchen firing (`fire-to-kitchen` aligned with window).
2. **Campus Validation**: Hostel delivery pain points and adoption assumptions (30% adoption, 20% fulfilment cost reduction) are hypotheses requiring an actual pilot at KL University.
3. **OAuth Redirect Allowlist**: `https://mcp.swiggy.com/auth/authorize` requires exact-match allowlisted redirect URIs (e.g., `http://localhost:8080/api/mcp/oauth/callback` or registered production HTTPS URLs).

---

## 5. Five-Minute Hackathon Demonstration Script
1. **0:00–1:00 — Problem & Proposal (`/`)**: Frame the KL University campus gate restriction problem hypotheses and why shared carts fail (students want different cuisines at different times).
2. **1:00–2:15 — Student App (`/student`)**: Show Rohith browsing Restaurant A (Biryani), comparing **ASAP (₹45)** vs **Gate Windows (₹41 when coordinated)**, picking **KL University Main Gate** and **8:30–8:45 PM**, and inspecting the explicit confirmation screen.
3. **2:15–3:30 — Operations & OR-Tools VRPTW (`/ops` & `/ops/batches/BATCH-1`)**: Click **Run KL 4-Student Demo**. Highlight **Batch 1** (`Restaurant A → Restaurant B → Restaurant C → KL University Main Gate` for Rohith, Mobina, Sneha) and **Batch 2** (`Restaurant D → KL Main Gate` for Meghana) with the explicit `EXCESSIVE_DETOUR` split explanation. Trigger **Simulate Gate Arrival** and show the notification in Student App. Run a live stress test (`Rider Capacity = 2` or `Delay Rest. C`).
4. **3:30–4:15 — Swiggy MCP Boundary (`/mcp`)**: Show the real Streamable HTTP + OAuth 2.1 PKCE implementation and transparent separation of real MCP tools vs simulated dispatch.
5. **4:15–5:00 — Business Case (`/business`)**: Walk through the 10,000-student campus model (4,800 coordinated orders, ₹9/order savings split ₹4/₹2/₹3, Low/Base/High scenarios, zero double-counting) and adjust sliders live for Q&A.
