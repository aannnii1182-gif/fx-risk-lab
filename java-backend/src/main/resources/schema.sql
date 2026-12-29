CREATE TABLE IF NOT EXISTS fx_guard (
    id INT PRIMARY KEY
);

MERGE INTO fx_guard (id) KEY(id) VALUES (1);

CREATE TABLE IF NOT EXISTS fx_quotes (
    id VARCHAR(64) PRIMARY KEY,
    payload CLOB NOT NULL,
    cents BIGINT NOT NULL,
    expires_ms BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS fx_trades (
    id VARCHAR(64) PRIMARY KEY,
    quote_id VARCHAR(64) NOT NULL UNIQUE REFERENCES fx_quotes(id),
    payload CLOB NOT NULL,
    cents BIGINT NOT NULL,
    created_ms BIGINT NOT NULL
);
