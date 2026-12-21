package com.fxrisklab.risk;

import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/risk")
public class RiskController {

    private final VarCalculator calculator;

    public RiskController(VarCalculator calculator) {
        this.calculator = calculator;
    }

    @GetMapping("/var")
    public VarResponse calculate(
        @RequestParam("notional") BigDecimal notional,
        @RequestParam("volatility") BigDecimal volatility,
        @RequestParam("confidence") int confidence
    ) {
        try {
            return new VarResponse(
                calculator.calculate(
                    notional, volatility, confidence),
                confidence, "CNY");
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    public record VarResponse(
        BigDecimal var,
        int confidence,
        String currency
    ) {}
}
