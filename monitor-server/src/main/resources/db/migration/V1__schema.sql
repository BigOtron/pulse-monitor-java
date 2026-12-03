-- Every computer that ever connected. machine_key is the agent's --name.
CREATE TABLE machines (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    machine_key        TEXT        NOT NULL UNIQUE,
    hostname           TEXT        NOT NULL,
    os                 TEXT        NOT NULL,
    cpu_model          TEXT        NOT NULL,
    total_memory_bytes BIGINT      NOT NULL,
    first_seen         TIMESTAMPTZ NOT NULL,
    last_seen          TIMESTAMPTZ NOT NULL
);

-- One row per machine and second. ts is the time on the server.
CREATE TABLE metric_samples (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    machine_id       BIGINT           NOT NULL REFERENCES machines (id) ON DELETE CASCADE,
    ts               TIMESTAMPTZ      NOT NULL,
    cpu_user_pct     DOUBLE PRECISION NOT NULL,
    cpu_system_pct   DOUBLE PRECISION NOT NULL,
    cpu_idle_pct     DOUBLE PRECISION NOT NULL,
    mem_used_bytes   BIGINT           NOT NULL,
    mem_cached_bytes BIGINT,          -- unknown on Windows
    swap_used_bytes  BIGINT           NOT NULL,
    disk_read_bps    DOUBLE PRECISION NOT NULL,
    disk_write_bps   DOUBLE PRECISION NOT NULL,
    net_rx_bps       DOUBLE PRECISION NOT NULL,
    net_tx_bps       DOUBLE PRECISION NOT NULL,
    process_count    INTEGER          NOT NULL,
    thread_count     INTEGER          NOT NULL
);

-- The 20 processes with the most CPU of each sample.
CREATE TABLE process_samples (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sample_id  BIGINT           NOT NULL REFERENCES metric_samples (id) ON DELETE CASCADE,
    pid        INTEGER          NOT NULL,
    name       TEXT             NOT NULL,
    user_name  TEXT             NOT NULL,
    cpu_pct    DOUBLE PRECISION NOT NULL,
    mem_bytes  BIGINT,          -- unknown for some system processes
    threads    INTEGER,         -- unknown for some system processes
    start_time TIMESTAMPTZ      NOT NULL
);

CREATE TABLE alert_rules (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name             TEXT             NOT NULL UNIQUE,
    metric           TEXT             NOT NULL,
    operator         TEXT             NOT NULL CHECK (operator IN ('>', '<')),
    threshold        DOUBLE PRECISION NOT NULL,
    duration_seconds INTEGER          NOT NULL CHECK (duration_seconds >= 0),
    enabled          BOOLEAN          NOT NULL DEFAULT TRUE
);

-- resolved_at is empty while the alert is still open.
CREATE TABLE alerts (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    machine_id  BIGINT           NOT NULL REFERENCES machines (id) ON DELETE CASCADE,
    rule_id     BIGINT           NOT NULL REFERENCES alert_rules (id) ON DELETE CASCADE,
    value       DOUBLE PRECISION NOT NULL,
    raised_at   TIMESTAMPTZ      NOT NULL,
    resolved_at TIMESTAMPTZ,
    CHECK (resolved_at IS NULL OR resolved_at >= raised_at)
);

-- Who tried to quit which process, and how it ended.
CREATE TABLE commands_log (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    machine_id   BIGINT      NOT NULL REFERENCES machines (id) ON DELETE CASCADE,
    client_name  TEXT        NOT NULL,
    command      TEXT        NOT NULL,
    pid          INTEGER     NOT NULL,
    process_name TEXT        NOT NULL,
    force        BOOLEAN     NOT NULL,
    status       TEXT        NOT NULL CHECK (status IN ('OK', 'FAILED', 'TIMEOUT')),
    success      BOOLEAN     NOT NULL,
    message      TEXT        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL
);
