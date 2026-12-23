CREATE INDEX idx_tx_created_at ON transactions(created_at);
CREATE INDEX idx_notif_user_read ON notifications(user_id, read_flag);
CREATE INDEX idx_otp_email_purpose ON otp_codes(email, purpose);
CREATE INDEX idx_loans_status ON loans(status);
CREATE INDEX idx_approvals_status ON approval_requests(status);
