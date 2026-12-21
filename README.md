# FX Risk Lab V3 — Market Data Upgrade

Educational FX trading and standalone risk simulation. No real trades, no bank affiliation. This incremental release retains Python/FastAPI and SQLite; Java migration is a later milestone.

## Launch
From the directory containing app.py:
```bash
python -m pip install -r requirements.txt
python -m uvicorn app:app --host 0.0.0.0 --port 8000
```
Open the forwarded port 8000 in GitHub Codespaces, or http://localhost:8000 locally. Do not open index.html directly. API docs at /docs.

## Demo
1. Select External reference data, choose USD/CNY, BUY, amount 10000.
2. Request quote. The backend requests weekday reference-rate history from Frankfurter, derives the latest available rate and estimates volatility using the sample standard deviation of up to 60 consecutive weekday log returns. Source date and observation count appear in the UI.
3. Execute simulation within 30 seconds. A record appears in the blotter.
4. For offline testing, explicitly select Synthetic demo. Fixed illustrative assumptions are clearly labeled. Reference mode returns an error if the external source fails or history is insufficient/stale; it never silently substitutes demo numbers.

Reference source: https://frankfurter.dev/ — daily reference rates, not streaming executable prices. Quotes use a simulated spread (reference mode default 5 basis points full spread), not observed market bid/ask. Weekday filtering does not guarantee uninterrupted trading days. VaR is a simple normal approximation, not a GARCH fit or a portfolio risk model. Data cached for five minutes; source date remains visible. No real settlement, authentication, production-grade controls or multi-user isolation. Gross notional limit is cumulative simulated traded notional, not portfolio net exposure.

## Architecture
- app.html: page structure
- static/style.css: separate CSS
- static/app.js: UI and REST requests; no duplicate market calculation
- market_data.py: external provider, cache, input checks, volatility estimate
- app.py: quote/execute routes, risk calculation, persistence
- test_app.py: transaction tests (explicit demo mode)
- test_market_data.py: mocked external feed tests and asset checks
- fx_lab_v3.sqlite3: generated locally, excluded from git

Configuration via environment variables: FX_LIMIT_CENTS (default 100000000 cents), FX_SPREAD_BPS (default 5), FX_DB_PATH (default fx_lab_v3.sqlite3). Do not commit generated databases. Existing v2 database remains separate unless an explicit DB path is reused.

## Test
```bash
python -m unittest discover -v
```
Tests do not rely on the public API. External connectivity must be verified separately in the intended runtime. AI-assisted educational project.
