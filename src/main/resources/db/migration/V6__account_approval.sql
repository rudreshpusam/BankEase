-- Accounts that customers apply for wait as PENDING until a bank employee approves or rejects them.
-- Existing accounts keep their status. The status column is text, so the new values need no change to it.

-- What the customer asked to move in as the opening balance. No money moves before the approval.
ALTER TABLE accounts ADD COLUMN opening_amount DECIMAL(19, 2) NULL;
ALTER TABLE accounts ADD COLUMN opening_from_account VARCHAR(20) NULL;

-- Who decided, when, and what they noted.
ALTER TABLE accounts ADD COLUMN reviewed_by VARCHAR(255) NULL;
ALTER TABLE accounts ADD COLUMN reviewed_at DATETIME(6) NULL;
ALTER TABLE accounts ADD COLUMN review_remarks VARCHAR(255) NULL;
