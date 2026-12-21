"""Educational FX simulation; external reference rates, no real transactions."""
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path
from contextlib import closing
from datetime import datetime, timezone
import os
import sqlite3
import time
import uuid
from typing import Literal
from fastapi import FastAPI, HTTPException
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles
from market_data import MarketDataService, MarketUnavailable
from pydantic import BaseModel, Field

BASE = Path(__file__).parent
LIMIT_CENTS = int(os.environ.get("FX_LIMIT_CENTS", "100000000"))
TTL = 30
D = Decimal
# Configurable simulated spread, not an observed market bid/ask.
SPREAD_BPS = D(os.environ.get("FX_SPREAD_BPS", "5"))
Z = {0.95: D("1.644853626951"), 0.99: D("2.326347874041")}

class Ticket(BaseModel):
    pair: Literal["USD/CNY", "EUR/CNY", "BRL/CNY"]
    side: Literal["BUY", "SELL"]
    amount: int = Field(strict=True, ge=1, le=10_000_000)
    confidence: Literal[0.95, 0.99]
    data_mode: Literal["reference", "demo"] = "reference"

class Execution(BaseModel):
    quote_id: str = Field(min_length=1, max_length=64)

def cents(value):
    return int((value * 100).quantize(D("1"), rounding=ROUND_HALF_UP))

def calculate(t, snapshot):
    mid, vol = snapshot.mid, snapshot.volatility
    spread = mid * SPREAD_BPS / D("10000") if t.data_mode == "reference" else {"USD/CNY":D("0.0040"),"EUR/CNY":D("0.0060"),"BRL/CNY":D("0.0080")}[t.pair]
    bid, ask = mid-spread/2, mid+spread/2
    rate = ask if t.side == "BUY" else bid
    notional_cents = cents(rate*t.amount)
    var = D(notional_cents)/100*vol*Z[t.confidence]
    return dict(pair=t.pair, side=t.side, amount=t.amount, confidence=t.confidence,
                mid=float(mid), bid=float(bid), ask=float(ask), rate=float(rate),
                vol=float(vol), notional=notional_cents/100, var=round(float(var), 2),
                notional_cents=notional_cents, **snapshot.metadata())

def create_app(db_path=None, market_service=None):
    market = market_service or MarketDataService()
    path = str(db_path or os.environ.get("FX_DB_PATH", BASE/"fx_lab_v3.sqlite3"))
    app = FastAPI(title="FX Risk Lab", version="3.0", description="Simulated educational FX quotes and execution.")
    app.mount("/static", StaticFiles(directory=BASE/"static"), name="static")
    def connect():
        db = sqlite3.connect(path, timeout=10)
        db.row_factory = sqlite3.Row
        return db
    with closing(connect()) as db:
        db.executescript("""
        CREATE TABLE IF NOT EXISTS quotes (
            id TEXT PRIMARY KEY, pair TEXT NOT NULL, side TEXT NOT NULL,
            amount INTEGER NOT NULL, rate TEXT NOT NULL, confidence REAL NOT NULL,
            notional_cents INTEGER NOT NULL, var REAL NOT NULL, expires_at REAL NOT NULL, source TEXT, as_of TEXT
        );
        CREATE TABLE IF NOT EXISTS trades (
            id TEXT PRIMARY KEY, quote_id TEXT UNIQUE NOT NULL REFERENCES quotes(id),
            pair TEXT NOT NULL, side TEXT NOT NULL, amount INTEGER NOT NULL,
            rate TEXT NOT NULL, notional_cents INTEGER NOT NULL, var REAL NOT NULL,
            created_at TEXT NOT NULL, source TEXT, as_of TEXT
        );
        """)
        for table in ("quotes","trades"):
            columns = {row[1] for row in db.execute(f"PRAGMA table_info({table})")}
            for column in ("source","as_of"):
                if column not in columns:
                    db.execute(f"ALTER TABLE {table} ADD COLUMN {column} TEXT")
        db.commit()
    def used(db):
        return db.execute("SELECT COALESCE(SUM(notional_cents),0) FROM trades").fetchone()[0]
    def trade(row):
        return {"id":row["id"],"quote_id":row["quote_id"],"pair":row["pair"],
                "side":row["side"],"amount":row["amount"],"rate":float(row["rate"]),
                "notional":row["notional_cents"]/100,"var":row["var"],
                "time":row["created_at"],"status":"EXECUTED","source":row["source"],"as_of":row["as_of"]}
    @app.get("/")
    def home():
        return FileResponse(BASE/"app.html")
    @app.get("/api/state")
    def state():
        with closing(connect()) as db:
            rows=db.execute("SELECT * FROM trades ORDER BY created_at DESC").fetchall()
            gross=sum(r["notional_cents"] for r in rows)
            return {"gross_notional":gross/100,"limit":LIMIT_CENTS/100,"trades":[trade(r) for r in rows]}
    @app.post("/api/quote")
    def quote(t: Ticket):
        try:
            snapshot=market.snapshot(t.pair,t.data_mode)
        except MarketUnavailable as e:
            raise HTTPException(503,str(e)) from e
        q=calculate(t,snapshot)
        with closing(connect()) as db:
            if used(db)+q["notional_cents"]>LIMIT_CENTS:
                raise HTTPException(409,"Risk check rejected: gross CNY notional would exceed the limit.")
            qid=uuid.uuid4().hex
            expires=time.time()+TTL
            db.execute("INSERT INTO quotes VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                      (qid,t.pair,t.side,t.amount,str(q["rate"]),t.confidence,q["notional_cents"],q["var"],expires,q["source"],q["as_of"]))
            db.commit()
            return {**q,"quote_id":qid,"expires_at":expires}
    @app.post("/api/execute")
    def execute(e: Execution):
        with closing(connect()) as db:
            # Serialize risk recheck and insertion; duplicate quote ids return existing trade.
            db.execute("BEGIN IMMEDIATE")
            try:
                old=db.execute("SELECT * FROM trades WHERE quote_id=?",(e.quote_id,)).fetchone()
                if old:
                    db.commit()
                    return trade(old)
                q=db.execute("SELECT * FROM quotes WHERE id=?",(e.quote_id,)).fetchone()
                if not q: raise HTTPException(404,"Quote not found.")
                if time.time()>=q["expires_at"]: raise HTTPException(409,"Quote expired. Request a new quote.")
                if used(db)+q["notional_cents"]>LIMIT_CENTS:
                    raise HTTPException(409,"Risk check rejected: gross CNY notional would exceed the limit.")
                tid="FX-"+uuid.uuid4().hex[:10].upper()
                stamp=datetime.now(timezone.utc).isoformat()
                db.execute("INSERT INTO trades VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                           (tid,e.quote_id,q["pair"],q["side"],q["amount"],q["rate"],q["notional_cents"],q["var"],stamp,q["source"],q["as_of"]))
                row=db.execute("SELECT * FROM trades WHERE id=?",(tid,)).fetchone()
                db.commit()
                return trade(row)
            except Exception:
                db.rollback()
                raise
    return app

app=create_app()
