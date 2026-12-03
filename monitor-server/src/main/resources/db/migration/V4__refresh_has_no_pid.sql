-- Refresh requests are logged too, and they have no process.
ALTER TABLE commands_log ALTER COLUMN pid DROP NOT NULL;
