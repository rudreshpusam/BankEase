-- Job role of a bank employee (Branch Manager, Loan Officer, Teller, ...).
-- It decides the default permissions and the approval limits for loans, claims and checker approvals.
ALTER TABLE users ADD COLUMN designation VARCHAR(40) NULL;
