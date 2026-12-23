-- Interest rates move from code into a table with history and maker-checker approval.
CREATE TABLE IF NOT EXISTS interest_rates (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    rate_code VARCHAR(40) NOT NULL,
    annual_rate DECIMAL(5, 2) NOT NULL,
    previous_rate DECIMAL(5, 2),
    effective_from DATE NOT NULL,
    status VARCHAR(20) NOT NULL,
    reason VARCHAR(255),
    proposed_by VARCHAR(255) NOT NULL,
    proposed_at DATETIME(6) NOT NULL,
    reviewed_by VARCHAR(255),
    reviewed_at DATETIME(6),
    remarks VARCHAR(255)
);

CREATE INDEX idx_rates_code_status_from ON interest_rates(rate_code, status, effective_from);

-- Today's rates (the values that used to be hard-coded), so nothing changes for customers.
INSERT INTO interest_rates (rate_code, annual_rate, effective_from, status, reason, proposed_by, proposed_at, reviewed_by, reviewed_at)
VALUES
    ('SAVINGS',        3.50,  '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP),
    ('FD_UNDER_1Y',    6.50,  '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP),
    ('FD_1Y_TO_2Y',    7.00,  '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP),
    ('FD_2Y_PLUS',     7.50,  '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP),
    ('RD_UNDER_1Y',    6.75,  '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP),
    ('RD_1Y_PLUS',     7.25,  '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP),
    ('LOAN_HOME',      8.50,  '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP),
    ('LOAN_EDUCATION', 8.00,  '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP),
    ('LOAN_AUTO',      9.25,  '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP),
    ('LOAN_BUSINESS',  10.75, '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP),
    ('LOAN_PERSONAL',  11.50, '2000-01-01', 'APPROVED', 'Opening rate', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP);

-- Branch Managers approve rate changes and may also propose them.
INSERT INTO user_permissions (user_id, permission)
SELECT u.id, 'APPROVE_RATES' FROM users u
WHERE u.designation = 'BRANCH_MANAGER'
  AND NOT EXISTS (SELECT 1 FROM user_permissions p WHERE p.user_id = u.id AND p.permission = 'APPROVE_RATES');

INSERT INTO user_permissions (user_id, permission)
SELECT u.id, 'PROPOSE_RATES' FROM users u
WHERE u.designation = 'BRANCH_MANAGER'
  AND NOT EXISTS (SELECT 1 FROM user_permissions p WHERE p.user_id = u.id AND p.permission = 'PROPOSE_RATES');
