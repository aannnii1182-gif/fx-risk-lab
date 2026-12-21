package com.fxrisklab.market;

import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class DemoMarketDataProvider implements MarketDataProvider {

    public String mode() {
        return "demo";
    }

    public MarketSnapshot snapshot(String pair) {
        String[] values = switch (pair) {
            case "USD/CNY" -> new String[]{"7.2000", "0.0017"};
            case "EUR/CNY" -> new String[]{"7.8500", "0.0044"};
            case "BRL/CNY" -> new String[]{"1.3500", "0.0076"};
            default -> throw new IllegalArgumentException("Unsupported pair");
        };

        return new MarketSnapshot(
            new BigDecimal(values[0]),
            new BigDecimal(values[1]),
            "Synthetic demo", null, 0);
    }
}
