package com.fxrisklab.market;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class FrankfurterMarketDataProvider implements MarketDataProvider {

    private final HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5)).build();

    private final ObjectMapper mapper;

    public FrankfurterMarketDataProvider(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String mode() {
        return "reference";
    }

    public record Rate(
        String date, String base, String quote, BigDecimal rate
    ) {}

    public MarketSnapshot snapshot(String pair) {
        return cache.get(pair, () -> loadSnapshot(pair));
    }

    private final TimedCache<MarketSnapshot> cache =
        new TimedCache<>(java.time.Duration.ofMinutes(5), System::nanoTime);

    private MarketSnapshot loadSnapshot(String pair) {
        String[] currencies = pair.split("/");
        String base = currencies[0];
        String quote = currencies[1];
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        String url = "https://api.frankfurter.dev/v2/rates"
            + "?base=" + base + "&quotes=" + quote
            + "&from=" + today.minusDays(100)
            + "&to=" + today;

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8)).GET().build();

            var response = client.send(
                request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                throw new IllegalStateException("External API error");
            }

            List<Rate> rows = mapper.readValue(
                response.body(), new TypeReference<List<Rate>>() {});

            TreeMap<LocalDate, BigDecimal> rates = new TreeMap<>();

            for (Rate row : rows) {
                LocalDate day = LocalDate.parse(row.date());

                if (!base.equals(row.base())
                    || !quote.equals(row.quote())
                    || row.rate() == null
                    || row.rate().signum() <= 0
                    || day.isAfter(today)) {
                    throw new IllegalStateException("Invalid reference data");
                }

                if (day.getDayOfWeek().getValue() <= 5) {
                    BigDecimal previous = rates.putIfAbsent(day, row.rate());
                    if (previous != null && previous.compareTo(row.rate()) != 0) {
                        throw new IllegalStateException("Conflicting rates");
                    }
                }
            }

            if (rates.size() < 31 ||
                rates.lastKey().isBefore(today.minusDays(7))) {
                throw new IllegalStateException("Insufficient or stale data");
            }

            List<BigDecimal> prices = new ArrayList<>(rates.values());
            prices = prices.subList(
                Math.max(0, prices.size() - 61), prices.size());

            List<Double> returns = new ArrayList<>();

            for (int i = 1; i < prices.size(); i++) {
                returns.add(Math.log(
                    prices.get(i).doubleValue() /
                    prices.get(i - 1).doubleValue()));
            }

            double mean = returns.stream()
                .mapToDouble(Double::doubleValue).average().orElseThrow();

            double variance = returns.stream()
                .mapToDouble(r -> Math.pow(r - mean, 2))
                .sum() / (returns.size() - 1);

            double volatility = Math.sqrt(variance);

            if (!Double.isFinite(volatility) || volatility <= 0) {
                throw new IllegalStateException("Invalid volatility");
            }

            return new MarketSnapshot(
                rates.lastEntry().getValue(),
                BigDecimal.valueOf(volatility),
                "Frankfurter reference rates",
                rates.lastKey().toString(),
                returns.size());

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Reference request interrupted", e);
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(FrankfurterMarketDataProvider.class)
                .warn("Reference data request failed for {}", pair, e);
            throw new IllegalStateException("Reference data unavailable", e);
        }
    }
}
