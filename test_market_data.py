import math
import statistics
import tempfile
import unittest
from datetime import date, timedelta
from pathlib import Path
import httpx
from fastapi.testclient import TestClient
from market_data import MarketDataService
from app import create_app

TODAY = date(2026,12,21)

def fixture():
    days = [TODAY-timedelta(days=i) for i in range(100,-1,-1)]
    return [{"date":d.isoformat(),"base":"USD","quote":"CNY",
             "rate":7.1 + i*.001 + (i%3)*.004}
            for i,d in enumerate(days) if d.weekday()<5]

class MarketTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.db=Path(self.temp.name)/"test.sqlite3"
        self.calls=[]
        self.rows=fixture()
        def fetch(params):
            self.calls.append(params)
            return self.rows
        self.service=MarketDataService(fetch=fetch,today=lambda:TODAY)
        self.client=TestClient(create_app(self.db,self.service))

    def tearDown(self):
        self.client.close()
        self.temp.cleanup()

    def request(self, mode="reference"):
        return self.client.post("/api/quote",json={"pair":"USD/CNY","side":"BUY",
            "amount":10000,"confidence":0.99,"data_mode":mode})

    def test_reference_quote_and_volatility(self):
        r=self.request()
        self.assertEqual(r.status_code,200,r.text)
        q=r.json()
        self.assertEqual(q["mid"], self.rows[-1]["rate"])
        self.assertEqual(q["source"],"Frankfurter reference rates")
        self.assertEqual(q["as_of"],TODAY.isoformat())
        self.assertEqual(q["observations"],60)
        rates=[row["rate"] for row in self.rows[-61:]]
        expected=statistics.stdev(math.log(b/a) for a,b in zip(rates,rates[1:]))
        self.assertAlmostEqual(q["vol"],expected,places=10)
        self.assertEqual(self.calls[0]["base"],"USD")
        self.assertEqual(self.calls[0]["quotes"],"CNY")
        trade=self.client.post("/api/execute",json={"quote_id":q["quote_id"]}).json()
        self.assertEqual(trade["source"],q["source"])
        self.assertEqual(trade["as_of"],q["as_of"])

    def test_cache_explicit(self):
        self.assertFalse(self.request().json()["cached"])
        self.assertTrue(self.request().json()["cached"])
        self.assertEqual(len(self.calls),1)

    def test_demo_no_external_call(self):
        self.assertEqual(self.request("demo").json()["source"],"Synthetic demo")
        self.assertEqual(len(self.calls),0)

    def test_bad_history_no_silent_fallback(self):
        self.rows=[]
        self.assertEqual(self.request().status_code,503)
        self.assertEqual(self.request("demo").status_code,200)

    def test_network_failure(self):
        def broken(params):
            raise httpx.ConnectError("offline")
        self.service.fetch=broken
        self.assertEqual(self.request().status_code,503)

    def test_stale_history(self):
        self.rows=self.rows[:-10]
        self.assertEqual(self.request().status_code,503)

    def test_assets(self):
        for path in ("/","/static/style.css","/static/app.js"):
            self.assertEqual(self.client.get(path).status_code,200)
        html=self.client.get("/").text
        self.assertNotIn("<style>",html)
        self.assertNotIn('style="',html)

if __name__=="__main__":
    unittest.main()
