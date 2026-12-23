-- A customer's request to surrender a locker waits as SURRENDER_PENDING until a bank employee approves or
-- rejects it. Existing lockers keep their status. The status column is text, so the new value needs no change to it.

ALTER TABLE lockers ADD COLUMN surrender_requested_at DATETIME(6) NULL;

-- Who decided the latest request, when, and the reason if it was rejected.
ALTER TABLE lockers ADD COLUMN surrender_reviewed_by VARCHAR(255) NULL;
ALTER TABLE lockers ADD COLUMN surrender_reviewed_at DATETIME(6) NULL;
ALTER TABLE lockers ADD COLUMN surrender_remarks VARCHAR(255) NULL;
