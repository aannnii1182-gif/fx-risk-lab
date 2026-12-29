package com.fxrisklab;

import com.fxrisklab.risk.VarCalculator;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class FxRiskLabApplication {

    public static void main(String[] args) {
        SpringApplication.run(
            FxRiskLabApplication.class, args);
    }

    @Bean
    public VarCalculator varCalculator() {
        return new VarCalculator();
    }
}
