CREATE TABLE IF NOT EXISTS customers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(255),
    email VARCHAR(255) UNIQUE,
    phone VARCHAR(255) UNIQUE,
    address VARCHAR(255),
    date_of_birth DATE,
    pan_number VARCHAR(255) UNIQUE,
    created_at DATE
);

CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    full_name VARCHAR(255),
    employee_code VARCHAR(255),
    department VARCHAR(255),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    two_factor_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    role VARCHAR(255) NOT NULL,
    customer_id BIGINT UNIQUE,
    created_at DATETIME(6),
    CONSTRAINT fk_users_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE IF NOT EXISTS user_permissions (
    user_id BIGINT NOT NULL,
    permission VARCHAR(255),
    CONSTRAINT fk_user_permissions_user FOREIGN KEY (user_id) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS accounts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_number VARCHAR(20) NOT NULL UNIQUE,
    account_type VARCHAR(255) NOT NULL,
    balance DECIMAL(19, 2) NOT NULL,
    status VARCHAR(255) NOT NULL,
    customer_id BIGINT NOT NULL,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    CONSTRAINT fk_accounts_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE IF NOT EXISTS account_joint_holders (
    account_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    PRIMARY KEY (account_id, customer_id),
    CONSTRAINT fk_joint_account FOREIGN KEY (account_id) REFERENCES accounts(id),
    CONSTRAINT fk_joint_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE IF NOT EXISTS transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    reference_number VARCHAR(36) NOT NULL UNIQUE,
    type VARCHAR(255) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    balance_after DECIMAL(19, 2) NOT NULL,
    description VARCHAR(255),
    source_account_id BIGINT,
    target_account_id BIGINT,
    status VARCHAR(255) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_tx_source_account FOREIGN KEY (source_account_id) REFERENCES accounts(id),
    CONSTRAINT fk_tx_target_account FOREIGN KEY (target_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS loans (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    loan_number VARCHAR(24) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    linked_account_id BIGINT NOT NULL,
    loan_type VARCHAR(255) NOT NULL,
    principal_amount DECIMAL(19, 2) NOT NULL,
    annual_interest_rate DECIMAL(5, 2) NOT NULL,
    tenure_months INT NOT NULL,
    emi_amount DECIMAL(19, 2) NOT NULL,
    remaining_principal DECIMAL(19, 2) NOT NULL,
    emis_paid INT NOT NULL DEFAULT 0,
    status VARCHAR(255) NOT NULL,
    purpose VARCHAR(255),
    approved_by VARCHAR(255),
    created_at DATETIME(6),
    updated_at DATETIME(6),
    CONSTRAINT fk_loans_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_loans_account FOREIGN KEY (linked_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS fixed_deposits (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    fd_number VARCHAR(24) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    linked_account_id BIGINT NOT NULL,
    principal_amount DECIMAL(19, 2) NOT NULL,
    interest_rate DECIMAL(5, 2) NOT NULL,
    tenure_months INT NOT NULL,
    maturity_amount DECIMAL(19, 2) NOT NULL,
    status VARCHAR(255) NOT NULL,
    start_date DATE,
    maturity_date DATE,
    created_at DATETIME(6),
    CONSTRAINT fk_fd_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_fd_account FOREIGN KEY (linked_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS sip_plans (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sip_number VARCHAR(24) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    linked_account_id BIGINT NOT NULL,
    fund_name VARCHAR(255) NOT NULL,
    monthly_amount DECIMAL(19, 2) NOT NULL,
    total_installments INT NOT NULL,
    installments_paid INT NOT NULL DEFAULT 0,
    total_invested DECIMAL(19, 2) NOT NULL,
    estimated_value DECIMAL(19, 2) NOT NULL,
    expected_annual_return DECIMAL(5, 2) NOT NULL,
    status VARCHAR(255) NOT NULL,
    next_installment_date DATE,
    created_at DATETIME(6),
    CONSTRAINT fk_sip_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_sip_account FOREIGN KEY (linked_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS swp_plans (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    swp_number VARCHAR(24) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    linked_account_id BIGINT NOT NULL,
    fund_name VARCHAR(255) NOT NULL,
    initial_corpus DECIMAL(19, 2) NOT NULL,
    remaining_corpus DECIMAL(19, 2) NOT NULL,
    withdrawal_amount DECIMAL(19, 2) NOT NULL,
    frequency VARCHAR(255) NOT NULL,
    payouts_completed INT NOT NULL DEFAULT 0,
    status VARCHAR(255) NOT NULL,
    next_payout_date DATE,
    created_at DATETIME(6),
    CONSTRAINT fk_swp_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_swp_account FOREIGN KEY (linked_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS recurring_deposits (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    rd_number VARCHAR(24) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    linked_account_id BIGINT NOT NULL,
    monthly_installment DECIMAL(19, 2) NOT NULL,
    tenure_months INT NOT NULL,
    installments_paid INT NOT NULL DEFAULT 0,
    total_deposited DECIMAL(19, 2) NOT NULL,
    interest_rate DECIMAL(5, 2) NOT NULL,
    maturity_amount DECIMAL(19, 2) NOT NULL,
    status VARCHAR(255) NOT NULL,
    next_installment_date DATE,
    maturity_date DATE,
    created_at DATETIME(6),
    CONSTRAINT fk_rd_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_rd_account FOREIGN KEY (linked_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS insurance_policies (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    policy_number VARCHAR(24) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    linked_account_id BIGINT NOT NULL,
    insurance_type VARCHAR(255) NOT NULL,
    coverage_amount DECIMAL(19, 2) NOT NULL,
    premium_amount DECIMAL(19, 2) NOT NULL,
    tenure_years INT NOT NULL,
    status VARCHAR(255) NOT NULL,
    start_date DATE,
    next_premium_date DATE,
    end_date DATE,
    created_at DATETIME(6),
    CONSTRAINT fk_policy_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_policy_account FOREIGN KEY (linked_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS insurance_claims (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    claim_number VARCHAR(24) NOT NULL UNIQUE,
    policy_id BIGINT NOT NULL,
    claim_amount DECIMAL(19, 2) NOT NULL,
    approved_amount DECIMAL(19, 2),
    reason VARCHAR(255) NOT NULL,
    status VARCHAR(255) NOT NULL,
    reviewed_by VARCHAR(255),
    created_at DATETIME(6),
    reviewed_at DATETIME(6),
    CONSTRAINT fk_claim_policy FOREIGN KEY (policy_id) REFERENCES insurance_policies(id)
);

CREATE TABLE IF NOT EXISTS debit_cards (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    card_number VARCHAR(16) NOT NULL UNIQUE,
    card_holder_name VARCHAR(255) NOT NULL,
    customer_id BIGINT NOT NULL,
    linked_account_id BIGINT NOT NULL,
    expiry_date DATE,
    daily_limit DECIMAL(19, 2) NOT NULL,
    status VARCHAR(255) NOT NULL,
    created_at DATETIME(6),
    CONSTRAINT fk_dc_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_dc_account FOREIGN KEY (linked_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS credit_cards (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    card_number VARCHAR(16) NOT NULL UNIQUE,
    card_holder_name VARCHAR(255) NOT NULL,
    customer_id BIGINT NOT NULL,
    linked_account_id BIGINT NOT NULL,
    credit_limit DECIMAL(19, 2) NOT NULL,
    available_limit DECIMAL(19, 2) NOT NULL,
    outstanding_balance DECIMAL(19, 2) NOT NULL,
    reward_points BIGINT NOT NULL DEFAULT 0,
    billing_day INT NOT NULL DEFAULT 1,
    expiry_date DATE,
    status VARCHAR(255) NOT NULL,
    created_at DATETIME(6),
    CONSTRAINT fk_cc_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_cc_account FOREIGN KEY (linked_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS credit_card_statements (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    statement_number VARCHAR(24) NOT NULL UNIQUE,
    credit_card_id BIGINT NOT NULL,
    statement_date DATE NOT NULL,
    due_date DATE NOT NULL,
    total_due DECIMAL(19, 2) NOT NULL,
    minimum_due DECIMAL(19, 2) NOT NULL,
    late_fee_applied BOOLEAN NOT NULL DEFAULT FALSE,
    paid BOOLEAN NOT NULL DEFAULT FALSE,
    paid_at DATETIME(6),
    CONSTRAINT fk_cc_stmt_card FOREIGN KEY (credit_card_id) REFERENCES credit_cards(id)
);

CREATE TABLE IF NOT EXISTS beneficiaries (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    beneficiary_name VARCHAR(255) NOT NULL,
    account_number VARCHAR(24) NOT NULL,
    bank_name VARCHAR(255) NOT NULL,
    ifsc_code VARCHAR(20) NOT NULL,
    nickname VARCHAR(255),
    created_at DATETIME(6),
    CONSTRAINT fk_ben_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE IF NOT EXISTS notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    message VARCHAR(500) NOT NULL,
    type VARCHAR(255) NOT NULL,
    channel VARCHAR(255) NOT NULL,
    read_flag BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS otp_codes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    code VARCHAR(10) NOT NULL,
    purpose VARCHAR(255) NOT NULL,
    channel VARCHAR(255) NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL
);

CREATE TABLE IF NOT EXISTS approval_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_number VARCHAR(24) NOT NULL UNIQUE,
    action_type VARCHAR(255) NOT NULL,
    source_account_number VARCHAR(255),
    target_account_number VARCHAR(255),
    reference_id VARCHAR(255),
    amount DECIMAL(19, 2) NOT NULL,
    summary VARCHAR(255) NOT NULL,
    maker_email VARCHAR(255) NOT NULL,
    checker_email VARCHAR(255),
    status VARCHAR(255) NOT NULL,
    remarks VARCHAR(255),
    created_at DATETIME(6) NOT NULL,
    reviewed_at DATETIME(6)
);

CREATE TABLE IF NOT EXISTS upi_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    vpa VARCHAR(255) NOT NULL UNIQUE,
    account_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    qr_payload VARCHAR(300) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_upi_account FOREIGN KEY (account_id) REFERENCES accounts(id),
    CONSTRAINT fk_upi_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE IF NOT EXISTS external_transfers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    reference_number VARCHAR(32) NOT NULL UNIQUE,
    source_account_id BIGINT NOT NULL,
    beneficiary_name VARCHAR(255) NOT NULL,
    destination_account_number VARCHAR(255) NOT NULL,
    destination_bank_name VARCHAR(255) NOT NULL,
    routing_code VARCHAR(255) NOT NULL,
    rail VARCHAR(255) NOT NULL,
    currency VARCHAR(10) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    fee DECIMAL(19, 2) NOT NULL,
    clearing_status VARCHAR(255) NOT NULL,
    remarks VARCHAR(255),
    created_at DATETIME(6) NOT NULL,
    settled_at DATETIME(6),
    CONSTRAINT fk_ext_source_account FOREIGN KEY (source_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS bill_payments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    receipt_number VARCHAR(28) NOT NULL UNIQUE,
    account_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    category VARCHAR(255) NOT NULL,
    biller_name VARCHAR(255) NOT NULL,
    consumer_number VARCHAR(255) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    paid_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_bill_account FOREIGN KEY (account_id) REFERENCES accounts(id),
    CONSTRAINT fk_bill_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE IF NOT EXISTS standing_instructions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    instruction_number VARCHAR(24) NOT NULL UNIQUE,
    source_account_id BIGINT NOT NULL,
    target_account_number VARCHAR(255) NOT NULL,
    customer_id BIGINT NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    frequency VARCHAR(255) NOT NULL,
    next_run_date DATE NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    executions_count INT NOT NULL DEFAULT 0,
    description VARCHAR(255),
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_si_source_account FOREIGN KEY (source_account_id) REFERENCES accounts(id),
    CONSTRAINT fk_si_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE IF NOT EXISTS cheque_books (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    book_number VARCHAR(24) NOT NULL UNIQUE,
    account_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    start_leaf_number BIGINT NOT NULL,
    end_leaf_number BIGINT NOT NULL,
    total_leaves INT NOT NULL,
    issued_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_chqb_account FOREIGN KEY (account_id) REFERENCES accounts(id),
    CONSTRAINT fk_chqb_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE IF NOT EXISTS cheque_leaves (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    cheque_book_id BIGINT NOT NULL,
    cheque_number VARCHAR(20) NOT NULL UNIQUE,
    payee_name VARCHAR(255),
    amount DECIMAL(19, 2),
    status VARCHAR(255) NOT NULL,
    updated_at DATETIME(6),
    CONSTRAINT fk_chql_book FOREIGN KEY (cheque_book_id) REFERENCES cheque_books(id)
);

CREATE TABLE IF NOT EXISTS lockers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    locker_number VARCHAR(20) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    linked_account_id BIGINT NOT NULL,
    size VARCHAR(255) NOT NULL,
    annual_rent DECIMAL(19, 2) NOT NULL,
    status VARCHAR(255) NOT NULL,
    allocated_date DATE,
    next_rent_due_date DATE,
    created_at DATETIME(6),
    CONSTRAINT fk_lkr_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_lkr_account FOREIGN KEY (linked_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS locker_access_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    locker_id BIGINT NOT NULL,
    accessed_by VARCHAR(255) NOT NULL,
    remarks VARCHAR(255),
    accessed_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_lkr_log_locker FOREIGN KEY (locker_id) REFERENCES lockers(id)
);

CREATE TABLE IF NOT EXISTS forex_wallets (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    wallet_number VARCHAR(24) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    linked_inr_account_id BIGINT NOT NULL,
    currency VARCHAR(10) NOT NULL,
    balance DECIMAL(19, 2) NOT NULL,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    CONSTRAINT fk_fx_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_fx_account FOREIGN KEY (linked_inr_account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS support_tickets (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_number VARCHAR(24) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    category VARCHAR(255) NOT NULL,
    reference_number VARCHAR(255),
    disputed_amount DECIMAL(19, 2),
    subject VARCHAR(255) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    status VARCHAR(255) NOT NULL,
    resolution_notes VARCHAR(255),
    assigned_staff_email VARCHAR(255),
    created_at DATETIME(6),
    resolved_at DATETIME(6),
    CONSTRAINT fk_tkt_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE IF NOT EXISTS nominees (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    asset_type VARCHAR(255) NOT NULL,
    asset_reference VARCHAR(255) NOT NULL,
    nominee_name VARCHAR(255) NOT NULL,
    relationship VARCHAR(255) NOT NULL,
    date_of_birth DATE,
    share_percentage INT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_nom_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);
