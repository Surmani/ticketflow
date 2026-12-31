-- Security audit log: who did what, to whom, when and from which IP. Never passwords, tokens or e-mails: a failed login
-- for an e-mail is recorded with an HMAC (keyed hash) of the normalized e-mail only.
-- No foreign keys: the history must survive the deletion of a user.
CREATE TABLE audit_events (
    id             UUID         PRIMARY KEY,
    occurred_at    TIMESTAMPTZ  NOT NULL,
    event_type     VARCHAR(40)  NOT NULL,
    actor_user_id  UUID,
    target_user_id UUID,
    email_hash     VARCHAR(64),
    client_ip      VARCHAR(45),
    details        VARCHAR(200),
    CONSTRAINT ck_audit_events_email_hash CHECK (email_hash ~ '^[0-9a-f]{64}$')
);

CREATE INDEX ix_audit_events_occurred_at ON audit_events (occurred_at);
CREATE INDEX ix_audit_events_actor ON audit_events (actor_user_id, occurred_at);
CREATE INDEX ix_audit_events_target ON audit_events (target_user_id, occurred_at);
CREATE INDEX ix_audit_events_type ON audit_events (event_type, occurred_at);

-- Append-only: an audit event can never be changed. Old events are only deleted by the retention job.
CREATE FUNCTION audit_events_forbid_update() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_events is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER audit_events_no_update
    BEFORE UPDATE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION audit_events_forbid_update();
