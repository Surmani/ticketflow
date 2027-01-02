-- Venues: the places where events happen.
CREATE TABLE venues (
    id          UUID          PRIMARY KEY,
    name        VARCHAR(200)  NOT NULL,
    city        VARCHAR(100)  NOT NULL,
    address     VARCHAR(300)  NOT NULL,
    capacity    INTEGER       NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL,
    updated_at  TIMESTAMPTZ   NOT NULL,
    version     BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_venues_capacity CHECK (capacity BETWEEN 1 AND 200000),
    CONSTRAINT ck_venues_text_not_blank CHECK (
        length(trim(name)) > 0 AND length(trim(city)) > 0 AND length(trim(address)) > 0)
);

-- One venue per name in a city, whatever the letter case. Also protects against two admins creating it at once.
CREATE UNIQUE INDEX ux_venues_name_city ON venues (lower(name), lower(city));
-- The city filter (venues and events) compares lower-case values.
CREATE INDEX ix_venues_city ON venues (lower(city));

-- Every event takes place at a venue and has a category.
-- No release contains the event-service yet and no API could create events before this version, so the table is
-- empty: the columns can be NOT NULL without a default.
ALTER TABLE events
    ADD COLUMN category   VARCHAR(30)  NOT NULL,
    ADD COLUMN venue_id   UUID         NOT NULL,
    ADD COLUMN updated_at TIMESTAMPTZ  NOT NULL,
    ADD CONSTRAINT ck_events_category
        CHECK (category IN ('CONCERT', 'THEATER', 'SPORTS', 'COMEDY', 'FESTIVAL', 'CONFERENCE', 'OTHER')),
    -- A venue with events cannot be deleted, even by a bug that skips the service check.
    ADD CONSTRAINT fk_events_venue FOREIGN KEY (venue_id) REFERENCES venues (id) ON DELETE RESTRICT;

CREATE INDEX ix_events_venue ON events (venue_id);
CREATE INDEX ix_events_status_category_starts_at ON events (status, category, starts_at);
