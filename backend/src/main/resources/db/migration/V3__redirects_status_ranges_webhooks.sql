-- Expected status becomes a spec such as "200", "2xx", "200-299" or "200,204,3xx".
ALTER TABLE monitored_endpoints DROP CONSTRAINT monitored_endpoints_expected_status_check;
ALTER TABLE monitored_endpoints
    ALTER COLUMN expected_status TYPE VARCHAR(100) USING expected_status::text;

-- Opt-in redirect following; every hop is re-validated by the SSRF guard.
ALTER TABLE monitored_endpoints ADD COLUMN follow_redirects BOOLEAN NOT NULL DEFAULT FALSE;

-- Per-user incident webhook (Slack, Discord, or generic JSON).
ALTER TABLE users ADD COLUMN webhook_url VARCHAR(2048);

-- Retention deletes by time across all endpoints. Results are append-only and roughly
-- time-ordered, so a BRIN index serves that range scan at a fraction of a B-tree's cost.
CREATE INDEX ix_results_checked_at_brin ON monitoring_results USING brin (checked_at);
