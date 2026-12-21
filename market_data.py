"""Market data adapter. Reference prices are not executable market quotes."""
from dataclasses import dataclass, replace
from datetime import date, datetime, timedelta, timezone
from decimal import Decimal
import math
import statistics
import threading
import time
import httpx

D = Decimal
API_URL = "https://api.frankfurter.dev/v2/rates"
DEMO = {"USD/CNY": ("7.2000", "0.0017"),
        "EUR/CNY": ("7.8500", "0.0044"),
        "BRL/CNY": ("1.3500", "0.0076")}


class MarketUnavailable(Exception):
    pass


@dataclass(frozen=True)
class MarketSnapshot:
    mid: Decimal
    volatility: Decimal
    source: str
    as_of: str | None
    observations: int
    cached: bool = False

    def metadata(self):
        return {"source": self.source, "as_of": self.as_of,
                "observations": self.observations, "cached": self.cached}


class MarketDataService:
    def __init__(self, fetch=None, today=None, cache_seconds=300):
        self.fetch = fetch or self._fetch
        self.today = today or (lambda: datetime.now(timezone.utc).date())
        self.cache_seconds = cache_seconds
        self.cache = {}
        self.lock = threading.Lock()

    @staticmethod
    def _fetch(params):
        response = httpx.get(API_URL, params=params, timeout=8.0)
        response.raise_for_status()
        return response.json()

    def snapshot(self, pair, mode):
        if mode == "demo":
            mid, vol = DEMO[pair]
            return MarketSnapshot(D(mid), D(vol), "Synthetic demo", None, 0)
        with self.lock:
            cached = self.cache.get(pair)
            if cached and time.monotonic() - cached[0] < self.cache_seconds:
                return replace(cached[1], cached=True)
            end = self.today()
            try:
                base, quote = pair.split("/")
                rows = self.fetch({"base": base, "quotes": quote,
                                   "from": (end-timedelta(days=100)).isoformat(),
                                   "to": end.isoformat()})
                rates = {}
                for row in rows:
                    day = date.fromisoformat(row["date"])
                    rate = D(str(row["rate"]))
                    if (row["base"] != base or row["quote"] != quote or
                        not rate.is_finite() or rate <= 0 or day > end):
                        raise ValueError("Invalid reference rate")
                    if day.weekday() < 5:
                        if day in rates and rates[day] != rate:
                            raise ValueError("Conflicting daily rates")
                        rates[day] = rate
                dates = sorted(rates)[-61:]
                if len(dates) < 31 or (end-dates[-1]).days > 7:
                    raise ValueError("Insufficient or stale history")
                returns = [math.log(float(rates[b]/rates[a]))
                           for a,b in zip(dates, dates[1:])]
                vol = statistics.stdev(returns)
                if not math.isfinite(vol) or vol <= 0:
                    raise ValueError("Invalid volatility")
                result = MarketSnapshot(rates[dates[-1]], D(str(vol)),
                    "Frankfurter reference rates", dates[-1].isoformat(), len(returns))
            except (httpx.HTTPError, ValueError, TypeError, KeyError, ArithmeticError) as exc:
                raise MarketUnavailable("Reference data unavailable or invalid. Retry, or explicitly select synthetic demo.") from exc
            self.cache[pair] = (time.monotonic(), result)
            return result
