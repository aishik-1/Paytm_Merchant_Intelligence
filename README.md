# Paytm Merchant Intelligence

AI-powered merchant payment analytics, smart reconciliation, and payment-mix intelligence prototype built around the theme:

> **"Win the merchant's payment mix."**

> Independent concept prototype — not an official Paytm product. All data is synthetic (`PMI-0001`–`PMI-0180`), and the application does not connect to live Paytm APIs or process real payments.

---

## Key Capabilities

1. **Merchant Dashboard**
   - Real-time KPIs from MySQL: successful payment value, total transactions, success rate, and failed transaction count.
   - **Daily / Weekly / Monthly** analytics toggle (`Chart.js` line and bar views).
   - **Payment Mix Breakdown** doughnut chart (`UPI`, `CARD`, `WALLET`, `NETBANKING`) with volume shares.
2. **Smart Analytics & Merchant Growth Insights**
   - Week-over-week (7d) and month-over-month (30d) volume and success-rate comparisons.
   - Channel reliability & MDR fee cost diagnostics (`PAYTM_UPI_QR`, `PAYTM_SOUNDBOX_UPI`, `CREDIT_CARD`, `NETBANKING`, etc.).
   - Failure reason ranking (`BANK_TIMEOUT`, `ISSUER_DECLINED`, `INSUFFICIENT_FUNDS`, etc.) and statistical anomaly alerts.
   - Peak activity window detection and actionable **"Win the payment mix"** fee-savings recommendations.
3. **Smart Reconciliation**
   - Settlement summary: gross receipts, MDR fees deducted, expected net vs. settled amount, pending settlement, unmatched records, and discrepancy shortfalls.
   - Settlement batch table (`SET-YYYYMMDD`) and filterable exception queue (`DISCREPANCY`, `UNMATCHED`, `PENDING_SETTLEMENT`).
4. **Transaction Explorer**
   - SQL-backed search and filtering by reference/customer/reason, status, payment method, and date range, plus pagination.
5. **Grounded AI Merchant Assistant**
   - Answers natural-language merchant questions using **strictly backend-verified database metrics**—never allowing the LLM to invent financial numbers.
   - Supports optional OpenAI-compatible LLM narration (`LLM_GROUNDED` mode via server-side `LLM_API_KEY`) with automatic fallback to the deterministic verified engine (`DETERMINISTIC_VERIFIED` mode).
6. **Google Sign-In Authentication**
   - Clean merchant login gate using **Google Identity Services** on the frontend and cryptographic Google ID token verification (`NimbusJwtDecoder` against Google JWKS) on the Spring Boot backend.
   - Issues signed HS256 backend session JWTs and provisions merchant users in MySQL (`merchant_users` table).
   - Includes a local-only demo preview sign-in when `GOOGLE_CLIENT_ID` is not yet configured (automatically disabled once `GOOGLE_CLIENT_ID` is set).
7. **Merchant Payment Gateway Connector, Live Feed & CSV Import**
   - Connect a merchant gateway by **Merchant ID / Key ID**: supports **Razorpay (Test/Live REST API)** (`GET /v1/payments` with AES-256-GCM encrypted secrets) and a safe **Paytm Business Sandbox** adapter, with per-merchant data isolation (`merchant_id`).
   - **Live Multi-App Payment Feed** (`POST /api/payments/ingest`, `POST /api/payments/simulate`, `GET /api/payments/stream` SSE, and `POST /api/webhooks/payments` with `X-Webhook-Secret`) tracking Paytm UPI QR, Paytm Soundbox, GPay UPI, PhonePe UPI, Cards, and NetBanking in real time.
   - **CSV Statement Import** (`POST /api/transactions/import`) to upload synthetic/anonymized payment & settlement CSV files with deduplication.

---

## Technology Stack

- **Frontend:** HTML5, CSS3, Vanilla JavaScript, Chart.js (deployable on Vercel)
- **Backend:** Java 17+, Spring Boot 3.4.5, Spring Web, Spring Data JPA, Bean Validation (deployable via Docker on Render)
- **Database:** MySQL 8.4 (local via Docker Compose; H2 MySQL-mode for automated tests)
- **Testing:** JUnit 5, Spring Boot Test (`MockMvc`), Mockito

---

## Project Structure

```text
├── backend/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/example/merchantintelligence/
│       │   ├── config/          # CorsConfig, DemoDataLoader (180 synthetic txns)
│       │   ├── controller/      # ApiController (/api/**)
│       │   ├── dto/             # Immutable Java record DTOs
│       │   ├── exception/       # GlobalExceptionHandler (structured JSON errors)
│       │   ├── model/           # Transaction JPA entity
│       │   ├── repository/      # TransactionRepository & TransactionSpecifications
│       │   └── service/         # MerchantService, AnalyticsService, ReconciliationService, AssistantService, LlmClient
│       └── test/                # Unit & MockMvc integration tests (H2 profile)
├── database/
│   └── schema.sql               # MySQL table & index definitions
├── frontend/
│   ├── config.js                # Runtime API_BASE_URL config
│   ├── index.html
│   ├── styles.css
│   ├── app.js
│   └── vercel.json
├── docker-compose.yml           # Local MySQL 8.4 container
├── render.yaml                  # Render backend deployment blueprint
└── .env.example                 # Environment variable template
```

---

## Run Locally

### Prerequisites
- Java 17+
- Maven 3.9+
- Docker Desktop (for MySQL 8.4)
- Python 3 (or any static file server for `frontend/`)

### 1. Start MySQL
```bash
docker compose up -d
```

### 2. Enable Google Sign-In (Recommended)
1. Open [Google Cloud Console → Credentials](https://console.cloud.google.com/apis/credentials).
2. Create an **OAuth 2.0 Client ID** (Application type: **Web application**).
3. Under **Authorized JavaScript origins**, add:
   - `http://localhost:5500`
   - `http://127.0.0.1:5500`
   - Your deployed Vercel URL (later for production)
4. Copy the **Client ID** (`...apps.googleusercontent.com`) and export it before starting the backend:
   ```bash
   export GOOGLE_CLIENT_ID=your-client-id.apps.googleusercontent.com
   ```
   *(If you skip this step locally, the login screen still works in local preview mode via **Continue as Demo Merchant**.)*

### 3. Start the Spring Boot Backend
```bash
cd backend
mvn spring-boot:run
```
On startup, Spring Boot creates/updates the `transactions` schema and seeds 180 synthetic transactions over a 90-day window.

*(Optional)* To enable LLM-grounded narration, export your server-side API key before starting the backend:
```bash
export LLM_API_KEY=your_api_key_here
export LLM_MODEL=gpt-4o-mini
mvn spring-boot:run
```
Without `LLM_API_KEY`, the assistant automatically runs in `DETERMINISTIC_VERIFIED` mode using exact backend queries.

### 3. Start the Frontend
In a second terminal:
```bash
cd frontend
python3 -m http.server 5500
```
Open `http://localhost:5500` in your browser.

---

## Run Automated Tests

```bash
cd backend
mvn test
```
Tests run against an isolated in-memory H2 database (`test` Spring profile) and do not modify your Docker MySQL data.

---

## REST API Reference

Base URL (local): `http://localhost:8080/api`

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/health` | Service health status |
| `GET` | `/dashboard` | Overview KPIs (value, counts, success rate) |
| `GET` | `/insights` | Payment method totals & leading channel |
| `GET` | `/analytics/daily` | Daily successful volume series |
| `GET` | `/analytics/period?granularity=daily\|weekly\|monthly` | Period volume, transaction count, and success rate |
| `GET` | `/analytics/smart` | Period comparisons, channel reliability, failure causes, anomalies, peak windows & recommendations |
| `GET` | `/reconciliation` | Settlement summary, batches, and unmatched/discrepancy queue |
| `GET` | `/transactions` | Filtered transaction list (`status`, `paymentMethod`, `paymentChannel`, `settlementStatus`, `search`, `from`, `to`) |
| `GET` | `/transactions/search` | Paginated search (`page`, `size`) with filtered success total |
| `POST` | `/transactions/import` | Upload CSV statement to import & deduplicate transactions |
| `GET` | `/gateways` | List connected payment gateways for the signed-in merchant |
| `POST` | `/gateways/connect` | Connect Razorpay (Test/Live) or Paytm Sandbox MID & sync transactions |
| `POST` | `/gateways/sync` | Re-sync transactions from the active gateway |
| `POST` | `/gateways/switch` | Switch active workspace (`DEMO_STORE` or connected Merchant ID) |
| `POST` | `/payments/ingest` | Record a live payment event for the active merchant |
| `POST` | `/payments/simulate` | Simulate a multi-app live payment (Paytm QR, Soundbox, GPay, PhonePe, Card) |
| `GET` | `/payments/stream` | Server-Sent Events (SSE) stream of live payment events |
| `POST` | `/webhooks/payments` | External webhook receiver (requires `X-Webhook-Secret`) |
| `POST` | `/create-order` | Create a Razorpay Standard Checkout order (`amount` in paise &ge; 100) |
| `POST` | `/verify-payment` | Verify Razorpay HMAC-SHA256 signature and record verified receipt |
| `POST` | `/assistant` | Grounded AI assistant (`{"question": "..."}`) |

---

## Deployment Guide

### Backend (Render + Managed MySQL)
1. Provision a managed **MySQL 8** database (e.g., Railway, Aiven, or PlanetScale/RDS).
2. Create a Web Service on **Render** using [render.yaml](render.yaml) and [backend/Dockerfile](backend/Dockerfile).
3. Configure environment variables in Render (never commit secrets):
   - `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
   - `FRONTEND_ORIGIN` (your Vercel URL, e.g., `https://paytm-merchant-intelligence.vercel.app`)
   - `LLM_API_KEY`, `LLM_MODEL` (optional)

### Frontend (Vercel)
1. Update `API_BASE_URL` in [frontend/config.js](frontend/config.js) to your deployed Render `/api` URL.
2. Deploy the `frontend/` directory on **Vercel** (uses [frontend/vercel.json](frontend/vercel.json)).

---

## Security & Prototype Notes
- Uses synthetic demo records only; no real customer PII or live payment gateway credentials.
- All API keys and DB credentials remain server-side via environment variables.
- Before production use, add merchant authentication/RBAC, rate limiting, and audit logging.
