-- Security hardening from the money-flow review.

-- Optimistic locking: a second, simultaneous change to the same row fails instead of paying out twice.
ALTER TABLE accounts ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE fixed_deposits ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE recurring_deposits ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE swp_plans ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE sip_plans ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE cheque_leaves ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE credit_cards ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE loans ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE approval_requests ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE insurance_claims ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE forex_wallets ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE interest_rates ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE external_transfers ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE standing_instructions ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- OTP codes are stored as a SHA-256 hash, and wrong tries are counted.
ALTER TABLE otp_codes MODIFY COLUMN code VARCHAR(100) NOT NULL;
ALTER TABLE otp_codes ADD COLUMN attempts INT NOT NULL DEFAULT 0;
UPDATE otp_codes SET used = TRUE WHERE used = FALSE;

-- Tokens issued before a password change or deactivation stop working.
ALTER TABLE users ADD COLUMN credentials_changed_at DATETIME(6) NULL;

-- Periodic jobs (monthly savings interest) run once per period.
CREATE TABLE IF NOT EXISTS batch_runs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    job VARCHAR(60) NOT NULL,
    period VARCHAR(20) NOT NULL,
    ran_at DATETIME(6) NOT NULL,
    result_count INT NOT NULL,
    CONSTRAINT uk_batch_runs_job_period UNIQUE (job, period)
);
