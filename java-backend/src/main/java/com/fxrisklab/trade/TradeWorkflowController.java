package com.fxrisklab.trade;

import java.util.Map;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class TradeWorkflowController {

    private final QuotePricingService pricing;
    private final TradeExecutionService execution;

    public TradeWorkflowController(
            QuotePricingService pricing,
            TradeExecutionService execution) {
        this.pricing = pricing;
        this.execution = execution;
    }

    public record ExecutionRequest(String quote_id) {}

    @PostMapping("/quote")
    public ObjectNode quote(
            @RequestBody QuotePricingService.Ticket ticket) {

        QuotePricingService.QuotePreview preview;
        try {
            preview = pricing.preview(ticket);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, e.getMessage()
            );
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Reference data unavailable. Try again or select demo mode."
            );
        }

        return execution.issue(preview);
    }

    @PostMapping("/execute")
    public ObjectNode execute(@RequestBody ExecutionRequest request) {
        String id = request.quote_id();
        if (id == null || id.isBlank() || id.length() > 64) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Invalid quote ID."
            );
        }
        return execution.execute(id);
    }

    @GetMapping("/state")
    public Map<String, Object> state() {
        return execution.state();
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(
            ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode())
            .body(Map.of("detail",
                e.getReason() == null ? "Request rejected." : e.getReason()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> invalidBody() {
        return ResponseEntity.badRequest()
            .body(Map.of("detail", "Invalid request body."));
    }
}
