package com.fxrisklab.market;

import java.time.Duration;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TimedCacheTest {

    @Test
    void reusesAndRefreshesData() {
        AtomicLong time = new AtomicLong();
        AtomicInteger calls = new AtomicInteger();

        var cache = new TimedCache<Integer>(
            Duration.ofNanos(10), time::get
        );

        assertEquals(1, cache.get("USD/CNY", calls::incrementAndGet));
        assertEquals(1, cache.get("USD/CNY", calls::incrementAndGet));

        time.set(10);

        assertEquals(2, cache.get("USD/CNY", calls::incrementAndGet));
    }

    @Test
    void separatesCurrencyPairs() {
        var cache = new TimedCache<String>(
            Duration.ofMinutes(5), System::nanoTime
        );

        assertEquals("USD", cache.get("USD/CNY", () -> "USD"));
        assertEquals("EUR", cache.get("EUR/CNY", () -> "EUR"));
    }

    @Test
    void doesNotCacheFailures() {
        var cache = new TimedCache<String>(
            Duration.ofMinutes(5), System::nanoTime
        );

        assertThrows(IllegalStateException.class,
            () -> cache.get("USD/CNY", () -> {
                throw new IllegalStateException("Unavailable");
            }));

        assertEquals("Recovered",
            cache.get("USD/CNY", () -> "Recovered"));
    }
}
