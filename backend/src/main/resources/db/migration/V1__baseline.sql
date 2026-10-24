-- Baseline migration.
-- Establishes extensions later migrations rely on. Domain tables arrive in Phase 1.

CREATE EXTENSION IF NOT EXISTS pgcrypto;
