-- Used by the scheduled cleanup that deletes tokens some time after they expire.
CREATE INDEX ix_email_verification_tokens_expires_at ON email_verification_tokens (expires_at);
CREATE INDEX ix_password_reset_tokens_expires_at ON password_reset_tokens (expires_at);
CREATE INDEX ix_refresh_tokens_expires_at ON refresh_tokens (expires_at);
