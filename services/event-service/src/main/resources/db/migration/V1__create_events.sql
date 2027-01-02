-- Event catalog. Only PUBLISHED events are visible to the public.
CREATE TABLE events (
    id          UUID          PRIMARY KEY,
    name        VARCHAR(200)  NOT NULL,
    description VARCHAR(4000),
    starts_at   TIMESTAMPTZ   NOT NULL,
    status      VARCHAR(20)   NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL,
    version     BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_events_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CANCELLED')),
    CONSTRAINT ck_events_name_not_blank CHECK (length(trim(name)) > 0)
);

-- The public catalog lists published events by start time.
CREATE INDEX ix_events_status_starts_at ON events (status, starts_at, id);
