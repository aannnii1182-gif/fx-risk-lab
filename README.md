# FX Risk Lab

![CI](../../actions/workflows/ci.yml/badge.svg)

An interactive FX trading and risk management simulator
designed to demonstrate banking technology workflows,
market risk analytics and pre-trade risk controls.

## Business Objective

Simulate the foreign exchange trading lifecycle by
integrating quotation, risk assessment, trade execution
and transaction monitoring into one application.

## Key Features

- FX quotation and simulated buy/sell execution
- One-day Value at Risk (VaR) at 95% and 99% confidence
- Pre-trade exposure and gross notional limit checks
- Quote expiration and duplicate execution prevention
- Persistent transaction records using SQLite
- Interactive dashboard and REST API documentation
- Automated testing through GitHub Actions

## Technology Stack

| Component | Technology |
|---|---|
| Frontend | HTML, CSS, JavaScript |
| Backend | Python, FastAPI |
| Database | SQLite |
| Risk Model | Parametric VaR |
| Version Control | Git, GitHub |
| Testing | Python unittest |
| Continuous Integration | GitHub Actions |
| Development Environment | GitHub Codespaces |

## System Architecture

```text
Trading Dashboard
       |
   REST API
       |
FastAPI Backend
       |
Risk Validation & Execution
       |
SQLite Database
```

## Risk Methodology

One-day VaR is calculated using the absolute CNY
notional, assumed daily volatility and the normal
distribution quantile.

The application applies a simulated CNY 1,000,000
gross notional limit.

## Getting Started

```bash
python -m pip install -r requirements.txt
python -m uvicorn app:app --host 0.0.0.0 --port 8000
```

Open the application on port 8000.
Interactive API documentation is available at `/docs`.

## Automated Testing

```bash
python -m unittest -v test_app
```

GitHub Actions automatically runs tests when code
is pushed or a pull request is created.

## Development Approach

This personal portfolio project was developed using
AI-assisted coding, combining financial risk management
knowledge with software development workflows.

The development process included requirements definition,
prototype iteration, manual validation, version control
and automated testing.

## Limitations

This is an educational simulation using illustrative
exchange rates and fixed volatility assumptions.
It does not use live market data, execute real trades,
fit GARCH models or represent a production banking system.
