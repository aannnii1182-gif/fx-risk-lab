package com.fxrisklab.market;

import java.math.BigDecimal;

public record MarketSnapshot(
    BigDecimal mid,
    BigDecimal volatility,
    String source,
    String asOf,
    int observations
) {}
