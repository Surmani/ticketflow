-- Audit events can only be deleted by the retention job, which removes events older than its retention period (at
-- least 30 days, checked at startup). Deleting a younger event, or emptying the table with TRUNCATE, is refused, so an
-- injected or mistaken statement cannot erase recent history. A database role that owns the table can still disable
-- these triggers: in production the application should use a role that does not own the schema (see the README).
CREATE FUNCTION audit_events_forbid_recent_delete() RETURNS trigger AS $$
BEGIN
    IF OLD.occurred_at > now() - INTERVAL '30 days' THEN
        RAISE EXCEPTION 'audit_events: events younger than 30 days cannot be deleted';
    END IF;
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER audit_events_no_recent_delete
    BEFORE DELETE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION audit_events_forbid_recent_delete();

CREATE FUNCTION audit_events_forbid_truncate() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_events cannot be truncated';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER audit_events_no_truncate
    BEFORE TRUNCATE ON audit_events
    FOR EACH STATEMENT EXECUTE FUNCTION audit_events_forbid_truncate();
