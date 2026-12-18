# FX Risk Lab (V2)

Independent educational simulator, no affiliation with any financial institution. Uses fixed illustrative rates and volatility, not real orders, market data or GARCH. The V1 index.html (if retained) is a standalone browser prototype; V2 uses FastAPI and SQLite.

## Run
In the project directory:
```bash
python3 -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
python -m uvicorn app:app --host 0.0.0.0 --port 8000
```
Open http://localhost:8000. API documentation: http://localhost:8000/docs.
For Codespaces use the forwarded port (8000). Do not expose this demonstration with private data.

## How it works
- POST /api/quote: validates ticket; calculates illustrative bid/ask, CNY gross notional, standalone parametric VaR and 30-second quote.
- POST /api/execute: checks expiry and limit again, records one trade per quote ID, returns existing trade on identical retry.
- GET /api/state: reads stored trades and gross exposure.
- SQLite stores quotes and trades; amounts are compared using integer cents. A write transaction serializes execution and limit recheck.
- Standalone VaR assumes normal zero-mean return, fixed daily volatility, no netting or portfolio correlation.
- V2 has no authentication, real market data, production controls, multiple-user isolation, or actual settlement.

## Test
Before starting server or in another terminal: `python -m unittest -v test_app`.
Tests cover normal quote/execution, risk rejection, expiry, duplicate execution, stale exposure recheck, validation, unknown quote and persistence.

AI-assisted educational prototype. Review the code and validate behavior before describing it in an interview.
