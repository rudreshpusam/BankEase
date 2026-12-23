-- Branches of the bank. Every customer has a home branch, and every employee works in one branch.
-- Accounts, loans, cards and requests belong to the branch of their customer, so they need no column of their own.
CREATE TABLE branches (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    city VARCHAR(100) NOT NULL,
    address VARCHAR(255) NULL,
    ifsc_code VARCHAR(11) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_branches_name UNIQUE (name),
    CONSTRAINT uk_branches_ifsc_code UNIQUE (ifsc_code)
);

-- Everyone who is here already starts in one branch, so nobody loses access to anything.
INSERT INTO branches (name, city, ifsc_code, active, created_at)
VALUES ('Main Branch', 'Head Office', 'NOVA0001001', TRUE, CURRENT_TIMESTAMP);

ALTER TABLE customers ADD COLUMN branch_id BIGINT NULL;
UPDATE customers SET branch_id = (SELECT id FROM branches WHERE ifsc_code = 'NOVA0001001');
ALTER TABLE customers MODIFY COLUMN branch_id BIGINT NOT NULL;
ALTER TABLE customers ADD CONSTRAINT fk_customers_branch FOREIGN KEY (branch_id) REFERENCES branches (id);

-- Empty for admins, who manage every branch, and for customers, whose branch is on their customer record.
ALTER TABLE users ADD COLUMN branch_id BIGINT NULL;
UPDATE users SET branch_id = (SELECT id FROM branches WHERE ifsc_code = 'NOVA0001001') WHERE role = 'EMPLOYEE';
ALTER TABLE users ADD CONSTRAINT fk_users_branch FOREIGN KEY (branch_id) REFERENCES branches (id);
