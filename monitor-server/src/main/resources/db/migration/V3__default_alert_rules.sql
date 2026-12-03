INSERT INTO alert_rules (name, metric, operator, threshold, duration_seconds) VALUES
    ('High CPU load', 'CPU_TOTAL', '>', 90, 30),
    ('High memory use', 'MEMORY_PERCENT', '>', 85, 60);
