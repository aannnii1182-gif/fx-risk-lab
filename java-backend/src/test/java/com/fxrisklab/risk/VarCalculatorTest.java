package com.fxrisklab.risk;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VarCalculatorTest {

    private final VarCalculator calculator =
        new VarCalculator();

    @Test
    void calculates99PercentVar() {
        assertEquals(new BigDecimal("284.82"),
            calculator.calculate(
                new BigDecimal("72020"),
                new BigDecimal("0.0017"), 99));
    }

    @Test
    void calculates95PercentVar() {
        assertEquals(new BigDecimal("201.39"),
            calculator.calculate(
                new BigDecimal("72020"),
                new BigDecimal("0.0017"), 95));
    }

    @Test
    void handlesNegativeExposure() {
        assertEquals(new BigDecimal("284.82"),
            calculator.calculate(
                new BigDecimal("-72020"),
                new BigDecimal("0.0017"), 99));
    }

    @Test
    void handlesZeroVolatility() {
        assertEquals(new BigDecimal("0.00"),
            calculator.calculate(
                new BigDecimal("72020"),
                BigDecimal.ZERO, 99));
    }

    @Test
    void rejectsInvalidConfidence() {
        assertThrows(IllegalArgumentException.class,
            () -> calculator.calculate(
                new BigDecimal("72020"),
                new BigDecimal("0.0017"), 90));
    }

    @Test
    void rejectsNegativeVolatility() {
        assertThrows(IllegalArgumentException.class,
            () -> calculator.calculate(
                new BigDecimal("72020"),
                new BigDecimal("-0.0017"), 99));
    }
}
