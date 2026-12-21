package com.fxrisklab.market;

import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/market")
public class MarketController {

    private final List<MarketDataProvider> providers;

    public MarketController(List<MarketDataProvider> providers) {
        this.providers = providers;
    }

    @GetMapping("/snapshot")
    public MarketSnapshot snapshot(
        @RequestParam("pair") String pair,
        @RequestParam("mode") String mode
    ) {
        if (!Set.of("USD/CNY", "EUR/CNY", "BRL/CNY").contains(pair)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Unsupported pair");
        }

        var provider = providers.stream()
            .filter(p -> p.mode().equals(mode))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Unsupported data mode"));

        try {
            return provider.snapshot(pair);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "Market data unavailable");
        }
    }
}
