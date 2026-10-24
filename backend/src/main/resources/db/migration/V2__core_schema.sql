-- Core domain: users, monitored endpoints, check results, incidents, alert attempts.

CREATE TABLE users (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name          VARCHAR(100) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX ux_users_email ON users (lower(email));

CREATE TABLE monitored_endpoints (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name             VARCHAR(100) NOT NULL,
    url              VARCHAR(2048) NOT NULL,
    http_method      VARCHAR(10)  NOT NULL,
    interval_seconds INTEGER      NOT NULL CHECK (interval_seconds BETWEEN 30 AND 86400),
    timeout_ms       INTEGER      NOT NULL CHECK (timeout_ms BETWEEN 100 AND 30000),
    expected_status  INTEGER      NOT NULL CHECK (expected_status BETWEEN 100 AND 599),
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    current_status   VARCHAR(10)  NOT NULL DEFAULT 'UNKNOWN',
    last_checked_at  TIMESTAMPTZ,
    next_check_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version          BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX ix_endpoints_user ON monitored_endpoints (user_id);
-- Scheduler claim query: active endpoints ordered by due time.
CREATE INDEX ix_endpoints_due ON monitored_endpoints (next_check_at) WHERE active;

CREATE TABLE monitoring_results (
    id               BIGSERIAL PRIMARY KEY,
    -- Producer-assigned id; makes Kafka redelivery a no-op.
    event_id         UUID        NOT NULL UNIQUE,
    endpoint_id      UUID        NOT NULL REFERENCES monitored_endpoints (id) ON DELETE CASCADE,
    checked_at       TIMESTAMPTZ NOT NULL,
    status           VARCHAR(10) NOT NULL,
    response_time_ms INTEGER,
    status_code      INTEGER,
    error_message    VARCHAR(500)
);

CREATE INDEX ix_results_endpoint_time ON monitoring_results (endpoint_id, checked_at DESC);

CREATE TABLE incidents (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    endpoint_id    UUID        NOT NULL REFERENCES monitored_endpoints (id) ON DELETE CASCADE,
    started_at     TIMESTAMPTZ NOT NULL,
    resolved_at    TIMESTAMPTZ,
    status         VARCHAR(10) NOT NULL,
    failure_reason VARCHAR(500),
    resolution     VARCHAR(10)
);

-- At most one open incident per endpoint, enforced by the database.
CREATE UNIQUE INDEX ux_incidents_one_open ON incidents (endpoint_id) WHERE status = 'OPEN';
CREATE INDEX ix_incidents_endpoint_time ON incidents (endpoint_id, started_at DESC);

CREATE TABLE alert_logs (
    id            BIGSERIAL PRIMARY KEY,
    incident_id   UUID        NOT NULL REFERENCES incidents (id) ON DELETE CASCADE,
    event_type    VARCHAR(10) NOT NULL,
    channel       VARCHAR(10) NOT NULL,
    status        VARCHAR(10) NOT NULL,
    attempts      INTEGER     NOT NULL DEFAULT 0,
    sent_at       TIMESTAMPTZ,
    error_message VARCHAR(500),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (incident_id, event_type, channel)
);
