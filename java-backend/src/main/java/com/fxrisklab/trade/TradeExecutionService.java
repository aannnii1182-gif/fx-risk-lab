package com.fxrisklab.trade;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TradeExecutionService {

    private final JdbcTemplate db;
    private final ObjectMapper mapper;
    private final long limit;

    public TradeExecutionService(
            JdbcTemplate db,
            ObjectMapper mapper,
            @Value("${fx.limit-cents:100000000}") long limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("Invalid gross limit");
        }
        this.db = db;
        this.mapper = mapper;
        this.limit = limit;
    }

    private record StoredQuote(
        String payload, long cents, long expires
    ) {}

    private record StoredTrade(
        String payload, long cents
    ) {}

    private void lock() {
        db.queryForObject(
            "SELECT id FROM fx_guard WHERE id=1 FOR UPDATE",
            Integer.class
        );
    }

    private long used() {
        return db.queryForObject(
            "SELECT COALESCE(SUM(cents),0) FROM fx_trades",
            Long.class
        );
    }

    private void checkLimit(long cents) {
        if (cents > limit - used()) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Risk check rejected: gross CNY notional would exceed the limit."
            );
        }
    }

    private BigDecimal money(long cents) {
        return BigDecimal.valueOf(cents, 2);
    }

    private ObjectNode read(String raw) {
        try {
            return (ObjectNode) mapper.readTree(raw);
        } catch (Exception e) {
            throw new IllegalStateException("Invalid stored record", e);
        }
    }

    @Transactional
    public ObjectNode issue(QuotePricingService.QuotePreview preview) {
        long cents = preview.notional()
            .movePointRight(2).longValueExact();

        lock();
        checkLimit(cents);

        String id = UUID.randomUUID().toString();
        long expires = System.currentTimeMillis() + 30000;

        ObjectNode q = mapper.valueToTree(preview);
        q.put("quote_id", id);
        q.put("expires_at", BigDecimal.valueOf(expires, 3));

        db.update(
            "INSERT INTO fx_quotes VALUES (?,?,?,?)",
            id, q.toString(), cents, expires
        );
        return q;
    }

    @Transactional
    public ObjectNode execute(String quoteId) {
        lock();

        var existing = db.query(
            "SELECT payload FROM fx_trades WHERE quote_id=?",
            (rs, n) -> read(rs.getString(1)),
            quoteId
        );

        if (!existing.isEmpty()) {
            return existing.getFirst();
        }

        var quotes = db.query(
            "SELECT payload,cents,expires_ms FROM fx_quotes WHERE id=?",
            (rs, n) -> new StoredQuote(
                rs.getString(1), rs.getLong(2), rs.getLong(3)
            ), quoteId
        );

        if (quotes.isEmpty()) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Quote not found."
            );
        }

        StoredQuote stored = quotes.getFirst();

        if (System.currentTimeMillis() >= stored.expires()) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Quote expired. Request a new quote."
            );
        }

        checkLimit(stored.cents());

        ObjectNode quote = read(stored.payload());
        ObjectNode trade = mapper.createObjectNode();

        for (String field : List.of(
                "pair", "side", "amount", "rate",
                "var", "source", "as_of")) {
            trade.set(field, quote.get(field));
        }

        String id = "FX-" + UUID.randomUUID()
            .toString().replace("-", "").substring(0, 12)
            .toUpperCase(Locale.ROOT);

        long now = System.currentTimeMillis();

        trade.put("id", id);
        trade.put("quote_id", quoteId);
        trade.put("notional", money(stored.cents()));
        trade.put("time", Instant.ofEpochMilli(now).toString());
        trade.put("status", "EXECUTED");

        db.update(
            "INSERT INTO fx_trades VALUES (?,?,?,?,?)",
            id, quoteId, trade.toString(), stored.cents(), now
        );

        return trade;
    }

    public Map<String, Object> state() {
        var rows = db.query(
            "SELECT payload,cents FROM fx_trades ORDER BY created_ms DESC,id DESC",
            (rs, n) -> new StoredTrade(
                rs.getString(1), rs.getLong(2)
            )
        );

        long gross = rows.stream()
            .mapToLong(StoredTrade::cents).sum();

        return Map.of(
            "backend", "V4 Java",
            "gross_notional", money(gross),
            "limit", money(limit),
            "trades", rows.stream()
                .map(r -> read(r.payload())).toList()
        );
    }
}
