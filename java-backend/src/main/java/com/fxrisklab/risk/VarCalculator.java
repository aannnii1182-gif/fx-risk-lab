package com.fxrisklab.risk;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class VarCalculator {

    private static final BigDecimal Z_95 =
        new BigDecimal("1.644853626951");

    private static final BigDecimal Z_99 =
        new BigDecimal("2.326347874041");

    public BigDecimal calculate(
        BigDecimal notional,
        BigDecimal volatility,
        int confidence
    ) {
        if (volatility.signum() < 0) {
            throw new IllegalArgumentException(
                "Volatility cannot be negative"
            );
        }

        BigDecimal z;

        if (confidence == 95) {
            z = Z_95;
        } else if (confidence == 99) {
            z = Z_99;
        } else {
            throw new IllegalArgumentException(
                "Unsupported confidence level"
            );
        }

        return notional.abs()
            .multiply(volatility)
            .multiply(z)
            .setScale(2, RoundingMode.HALF_UP);
    }
}
