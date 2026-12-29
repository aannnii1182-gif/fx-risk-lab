package com.fxrisklab.trade;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:workflowtest;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class TradeWorkflowTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;

    @BeforeEach
    void reset() {
        db.update("DELETE FROM fx_trades");
        db.update("DELETE FROM fx_quotes");
    }

    private String ticket(long amount) {
        return """
            {"pair":"USD/CNY","side":"BUY","amount":%d,
             "confidence":0.99,"data_mode":"demo"}
            """.formatted(amount);
    }

    private String quote(long amount) throws Exception {
        var response = mvc.perform(post("/api/quote")
            .contentType("application/json").content(ticket(amount)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        return mapper.readTree(response).get("quote_id").asText();
    }

    private String execute(String id) throws Exception {
        return mvc.perform(post("/api/execute")
            .contentType("application/json")
            .content("{\"quote_id\":\"" + id + "\"}"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
    }

    @Test
    void executionAndReplay() throws Exception {
        String id = quote(10000);
        String first = execute(id);
        String second = execute(id);

        assertEquals(
            mapper.readTree(first),
            mapper.readTree(second)
        );

        mvc.perform(get("/api/state"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.gross_notional").value(72020))
            .andExpect(jsonPath("$.trades.length()").value(1));
    }

    @Test
    void rejectsOversizedQuote() throws Exception {
        mvc.perform(post("/api/quote")
            .contentType("application/json")
            .content(ticket(1000000)))
            .andExpect(status().isConflict());
    }

    @Test
    void rejectsExpiredQuote() throws Exception {
        String id = quote(10000);
        db.update("UPDATE fx_quotes SET expires_ms=0 WHERE id=?", id);

        mvc.perform(post("/api/execute")
            .contentType("application/json")
            .content("{\"quote_id\":\"" + id + "\"}"))
            .andExpect(status().isConflict());
    }

    @Test
    void rechecksLimitAtExecution() throws Exception {
        String first = quote(100000);
        String second = quote(100000);

        execute(first);

        mvc.perform(post("/api/execute")
            .contentType("application/json")
            .content("{\"quote_id\":\"" + second + "\"}"))
            .andExpect(status().isConflict());

        mvc.perform(get("/api/state"))
            .andExpect(jsonPath("$.trades.length()").value(1));
    }

    @Test
    void dashboardAssetsAvailable() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());
        mvc.perform(get("/app.html")).andExpect(status().isOk());
        mvc.perform(get("/static/app.js")).andExpect(status().isOk());
        mvc.perform(get("/static/style.css")).andExpect(status().isOk());
    }

    @Test
    void fractionalAmountRejected() throws Exception {
        mvc.perform(post("/api/quote")
            .contentType("application/json")
            .content(ticket(10000).replace(
                "\"amount\":10000", "\"amount\":10000.5")))
            .andExpect(status().isBadRequest());
    }

    @Test
    void unknownQuoteRejected() throws Exception {
        mvc.perform(post("/api/execute")
            .contentType("application/json")
            .content("{\"quote_id\":\"missing\"}"))
            .andExpect(status().isNotFound());
    }

    @Test
    void concurrentExecutionsRespectGrossLimit() throws Exception {
        String first = quote(100000);
        String second = quote(100000);

        var start = new java.util.concurrent.CountDownLatch(1);

        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {

            var a = pool.submit(() -> {
                start.await();
                return mvc.perform(post("/api/execute")
                    .contentType("application/json")
                    .content("{\"quote_id\":\"" + first + "\"}"))
                    .andReturn().getResponse().getStatus();
            });

            var b = pool.submit(() -> {
                start.await();
                return mvc.perform(post("/api/execute")
                    .contentType("application/json")
                    .content("{\"quote_id\":\"" + second + "\"}"))
                    .andReturn().getResponse().getStatus();
            });

            start.countDown();

            var results = java.util.stream.Stream.of(
                a.get(15, java.util.concurrent.TimeUnit.SECONDS),
                b.get(15, java.util.concurrent.TimeUnit.SECONDS)
            ).sorted().toList();

            assertEquals(java.util.List.of(200,409), results);
        }

        mvc.perform(get("/api/state"))
            .andExpect(jsonPath("$.trades.length()").value(1));
    }

}
