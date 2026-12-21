import sqlite3
import tempfile
import unittest
from pathlib import Path
from fastapi.testclient import TestClient
from app import create_app

class Tests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.path=Path(self.temp.name)/"test.sqlite3"
        self.c=TestClient(create_app(self.path))
    def tearDown(self):
        self.c.close()
        self.temp.cleanup()
    def quote(self, amount=10000):
        return self.c.post("/api/quote",json={"pair":"USD/CNY","side":"BUY","amount":amount,"confidence":0.99,"data_mode":"demo"})
    def execute(self, quote_id):
        return self.c.post("/api/execute",json={"quote_id":quote_id})
    def test_home(self):
        self.assertEqual(self.c.get("/").status_code,200)
    def test_normal_trade_and_math(self):
        q=self.quote().json()
        self.assertEqual(q["notional"],72020)
        self.assertEqual(q["var"],284.82)
        self.assertEqual(self.execute(q["quote_id"]).status_code,200)
        self.assertEqual(self.c.get("/api/state").json()["gross_notional"],72020)
    def test_risk_limit(self):
        self.assertEqual(self.quote(1000000).status_code,409)
    def test_expiry(self):
        q=self.quote().json()
        with sqlite3.connect(self.path) as db:
            db.execute("UPDATE quotes SET expires_at=0 WHERE id=?",(q["quote_id"],))
        self.assertEqual(self.execute(q["quote_id"]).status_code,409)
    def test_idempotency(self):
        q=self.quote().json()
        a=self.execute(q["quote_id"]).json()
        b=self.execute(q["quote_id"]).json()
        self.assertEqual(a["id"],b["id"])
        self.assertEqual(len(self.c.get("/api/state").json()["trades"]),1)
    def test_execution_rechecks_remaining_limit(self):
        a=self.quote(100000).json()
        b=self.quote(100000).json()
        self.assertEqual(self.execute(a["quote_id"]).status_code,200)
        self.assertEqual(self.execute(b["quote_id"]).status_code,409)
    def test_invalid_amount(self):
        self.assertEqual(self.quote(-1).status_code,422)
    def test_unknown_quote(self):
        self.assertEqual(self.execute("missing").status_code,404)
    def test_persistence(self):
        self.execute(self.quote().json()["quote_id"])
        with TestClient(create_app(self.path)) as other:
            self.assertEqual(len(other.get("/api/state").json()["trades"]),1)

if __name__=="__main__":unittest.main()
