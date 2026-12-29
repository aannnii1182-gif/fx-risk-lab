package com.fxrisklab.market;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

public class TimedCache<T> {

    private record Entry<T>(T value, long storedAt) {}

    private final Map<String, Entry<T>> entries = new HashMap<>();
    private final long ttl;
    private final LongSupplier clock;

    public TimedCache(Duration ttl, LongSupplier clock) {
        this.ttl = ttl.toNanos();
        this.clock = clock;
    }

    public synchronized T get(String key, Supplier<T> loader) {
        Entry<T> entry = entries.get(key);

        if (entry != null &&
                clock.getAsLong() - entry.storedAt() < ttl) {
            return entry.value();
        }

        T value = loader.get();

        entries.put(key, new Entry<>(value, clock.getAsLong()));
        return value;
    }
}
