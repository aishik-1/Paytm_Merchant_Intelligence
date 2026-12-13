# Paytm Merchant Intelligence

Full-stack student prototype for merchant payment analytics and a data-grounded assistant.

**Stack:** HTML/CSS/JavaScript + Chart.js, Java 17 + Spring Boot, MySQL 8.

> Independent concept prototype, not an official Paytm product. The app uses synthetic data and does not connect to Paytm or process payments.

## Run locally

1. Install Java 17+, Maven 3.9+ and Docker Desktop.
2. From the project root run `docker compose up -d`.
3. In another terminal run:
   `cd backend && mvn spring-boot:run`
4. In another terminal run:
   `cd frontend && python3 -m http.server 5500`
5. Open `http://localhost:5500`.

Backend API: `http://localhost:8080/api`

- `GET /health`
- `GET /dashboard`
- `GET /transactions`
- `GET /transactions?status=FAILED`
- `GET /analytics/daily`
- `GET /insights`
- `POST /assistant` with `{"question":"How many transactions failed?"}`

Demo database credentials are for local development only. Change them before deployment.

## Included
- Merchant dashboard and charts
- Transaction table and status filter
- Spring Boot REST API
- MySQL persistence and generated synthetic demo transactions
- Rule-based assistant baseline using backend-calculated metrics

## Not included yet
Real Paytm integration, payment processing, production authentication, multi-merchant permissions, or an LLM. The assistant is a transparent baseline, not a trained AI model. Add authentication, tests, validation, rate limits, secure secret handling and privacy review before production.
