package com.fxrisklab.trade;

import com.fxrisklab.market.*;
import com.fxrisklab.risk.VarCalculator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class QuotePricingService {

    private final List<MarketDataProvider> providers;
    private final VarCalculator calculator;
    private final BigDecimal spreadBps;

    public QuotePricingService(
        List<MarketDataProvider> providers,
        VarCalculator calculator,
        @Value("${fx.spread-bps:5}") BigDecimal spreadBps
    ) {
        this.providers = providers;
        this.calculator = calculator;
        this.spreadBps = spreadBps;
    }

    public record Ticket(
        String pair,
        String side,
        Long amount,
        BigDecimal confidence,
        String data_mode
    ) {}

    public record QuotePreview(
        String pair,
        String side,
        long amount,
        BigDecimal confidence,
        BigDecimal mid,
        BigDecimal bid,
        BigDecimal ask,
        BigDecimal rate,
        BigDecimal vol,
        BigDecimal notional,
        BigDecimal var,
        String source,
        String as_of,
        int observations
    ) {}

    public QuotePreview preview(Ticket ticket) {

        if (ticket.pair() == null ||
            !Set.of("USD/CNY", "EUR/CNY", "BRL/CNY")
                .contains(ticket.pair())) {
            throw new IllegalArgumentException("Unsupported currency pair");
        }

        if (!"BUY".equals(ticket.side()) &&
            !"SELL".equals(ticket.side())) {
            throw new IllegalArgumentException("Unsupported trade side");
        }

        if (ticket.amount() == null || ticket.amount() < 1 ||
            ticket.amount() > 10000000) {
            throw new IllegalArgumentException("Invalid trade amount");
        }

        if (ticket.confidence() == null) {
            throw new IllegalArgumentException("Missing confidence");
        }

        int confidence;

        if (ticket.confidence().compareTo(new BigDecimal("0.95")) == 0) {
            confidence = 95;
        } else if (ticket.confidence().compareTo(new BigDecimal("0.99")) == 0) {
            confidence = 99;
        } else {
            throw new IllegalArgumentException("Unsupported confidence");
        }

        String mode = ticket.data_mode() == null
            ? "reference" : ticket.data_mode();

        MarketDataProvider provider = providers.stream()
            .filter(p -> p.mode().equals(mode))
            .findFirst()
            .orElseThrow(() ->
                new IllegalArgumentException("Unsupported data mode"));

        MarketSnapshot market = provider.snapshot(ticket.pair());
        BigDecimal mid = market.mid();

        BigDecimal spread;

        if ("demo".equals(mode)) {
            spread = switch (ticket.pair()) {
                case "USD/CNY" -> new BigDecimal("0.0040");
                case "EUR/CNY" -> new BigDecimal("0.0060");
                case "BRL/CNY" -> new BigDecimal("0.0080");
                default -> throw new IllegalArgumentException("Invalid pair");
            };
        } else {
            spread = mid.multiply(spreadBps)
                .divide(new BigDecimal("10000"));
        }

        BigDecimal halfSpread = spread.divide(new BigDecimal("2"));

        BigDecimal bid = mid.subtract(halfSpread);
        BigDecimal ask = mid.add(halfSpread);

        BigDecimal rate = "BUY".equals(ticket.side()) ? ask : bid;

        BigDecimal notional = rate
            .multiply(BigDecimal.valueOf(ticket.amount()))
            .setScale(2, RoundingMode.HALF_UP);

        BigDecimal var = calculator.calculate(
            notional, market.volatility(), confidence);

        return new QuotePreview(
            ticket.pair(), ticket.side(), ticket.amount(),
            ticket.confidence(), mid, bid, ask, rate,
            market.volatility(), notional, var,
            market.source(), market.asOf(), market.observations());
    }
}
