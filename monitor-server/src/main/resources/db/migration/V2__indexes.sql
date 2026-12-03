-- History graphs: "this machine, this time range".
CREATE INDEX idx_metric_samples_machine_ts ON metric_samples (machine_id, ts DESC);

-- Clean-up: "everything older than". BRIN is a tiny index that works because rows arrive in time order.
CREATE INDEX idx_metric_samples_ts ON metric_samples USING brin (ts);

-- Join from samples to their processes, and fast deletes.
CREATE INDEX idx_process_samples_sample ON process_samples (sample_id);

-- At most one open alert per machine and rule.
CREATE UNIQUE INDEX uq_alerts_open ON alerts (machine_id, rule_id) WHERE resolved_at IS NULL;

CREATE INDEX idx_alerts_raised ON alerts (raised_at DESC);
CREATE INDEX idx_commands_log_created ON commands_log (created_at DESC);
