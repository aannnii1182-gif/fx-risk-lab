package com.fxrisklab.market;

public interface MarketDataProvider {
    String mode();
    MarketSnapshot snapshot(String pair);
}
