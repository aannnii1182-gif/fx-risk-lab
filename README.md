# FX Risk Lab V4 — Java Trading & Risk Simulation

![Java CI](../../actions/workflows/java-ci.yml/badge.svg)
![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-backend-green)

## Executive Summary

FX Risk Lab is an independent educational portfolio project that simulates an FX dealing workflow, combining external reference market data, quantitative risk assessment, pre-trade controls and transaction persistence.

V4 migrates the core backend from Python/FastAPI to Java/Spring Boot while retaining the Python implementation and shared web frontend.

It demonstrates how financial business requirements can be translated into modular software components, REST APIs, database transactions and automated tests.

## Key Features

- External daily FX reference rates through the Frankfurter API
- Historical volatility estimation using up to 60 weekday log returns
- One-day parametric Value at Risk at 95% and 99% confidence
- Simulated bid/ask pricing and 30-second quote validity
- CNY gross notional limit checks before quoting and executing
- Transaction locking to protect against concurrent limit breaches
- Idempotent execution to prevent duplicate trades
- H2 file-based database for persistent Java trade records
- Five-minute reference data cache
- Explicit offline demo mode
- Shared HTML, CSS and JavaScript frontend

## System Architecture

```mermaid
flowchart TD
    UI[HTML / CSS / JavaScript] --> API[Spring Boot REST Controllers]
    API --> Pricing[Quote Pricing Service]
    Pricing --> Provider[Market Data Provider Interface]
    Provider --> External[Frankfurter API + Cache]
    Provider --> Demo[Synthetic Demo Provider]
    Pricing --> Risk[VaR Calculator]
    API --> Execution[Trade Execution Service]
    Execution --> Controls[Risk Limit / Expiry / Idempotency]
    Controls --> DB[(H2 Database via JDBC)]
```

## Technology Stack

| Layer | Technology |
| --- | --- |
| Frontend | HTML, CSS, JavaScript |
| Backend | Java 21, Spring Boot |
| Market Data | Frankfurter API, Java HTTP Client |
| Risk Engine | BigDecimal, parametric VaR |
| Database | H2, JDBC |
| Build | Maven |
| Testing | JUnit, Spring Boot Test, MockMvc |
| CI | GitHub Actions |
| Legacy Backend | Python, FastAPI, SQLite |

## Run the Java Application

Requirements: JDK 21 or a compatible later JDK, Maven and internet access to download dependencies.

From the repository root:

```bash
mvn -f java-backend/pom.xml spring-boot:run
```

Open http://localhost:8080 or the forwarded port 8080 in GitHub Codespaces.

## Try the Simulator

1. Select USD/CNY and Reference data.
2. Enter an amount of 10,000 and choose 99% confidence.
3. Request a quote.
4. Execute within 30 seconds.
5. Review the saved trade and remaining gross limit.
6. Select Offline demo for a deterministic synthetic example.
7. Request an oversized amount to test risk rejection.

## REST API

| Method | Endpoint | Purpose |
| --- | --- | --- |
| GET | /api/market/snapshot | External or demo market data |
| GET | /api/risk/var | Standalone VaR calculation |
| POST | /api/trade/preview | Indicative pricing and risk preview |
| POST | /api/quote | Risk-checked expiring quote |
| POST | /api/execute | Simulated transaction execution |
| GET | /api/state | Trade blotter and limit utilisation |

## Risk Methodology

One-day standalone VaR:

    VaR = absolute CNY notional × daily volatility × normal quantile

Confidence levels are 95% and 99%. Notional is based on simulated execution pricing. The cumulative gross notional limit defaults to CNY 1,000,000.

The limit is based on gross executed notional, not net portfolio exposure.

## Automated Testing

Java:

```bash
mvn -f java-backend/pom.xml clean test
```

Coverage includes VaR calculations, caching, quote expiry, risk limit rejection, concurrent execution, duplicate execution, input validation and frontend assets.

The Java automated tests use deterministic demo data or local test fixtures rather than relying on external API availability.

The Python V3 implementation is also retained and tested:

```bash
python -m pip install -r requirements.txt
python -m unittest discover -v
```

See [V3 documentation](README-V3.md) for the Python launch instructions.

## Design Decisions & Limitations

- Daily reference rates are not streaming or executable market prices.
- Simulated bid/ask spreads are not observed market bid/ask spreads.
- The normal VaR approximation does not model tail risk or portfolio correlations.
- Reference mode reports data failures instead of silently substituting synthetic rates.
- The Java and Python backends use separate local databases.
- This is a modular educational application, not a production trading platform.
- Authentication, multi-user isolation, real settlement and production-grade controls are outside the project scope.
- AI-assisted development was used during implementation and learning.

No real money, live orders, investment recommendations or bank affiliation.
