package com.fxrisklab.trade;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/trade")
public class QuotePreviewController {

    private final QuotePricingService pricing;

    public QuotePreviewController(QuotePricingService pricing) {
        this.pricing = pricing;
    }

    @PostMapping("/preview")
    public QuotePricingService.QuotePreview preview(
        @RequestBody QuotePricingService.Ticket ticket
    ) {
        try {
            return pricing.preview(ticket);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Market data unavailable");
        }
    }
}
