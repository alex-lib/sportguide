ALTER TABLE app_schema.coaches ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE app_schema.catalog_submissions
    ADD COLUMN coach_id BIGINT,
    ADD COLUMN coach_version BIGINT,
    ADD COLUMN replace_photo BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT valid_coach_edit CHECK (
        (coach_id IS NULL AND coach_version IS NULL AND NOT replace_photo)
        OR (kind = 'COACH' AND coach_id IS NOT NULL AND coach_version IS NOT NULL)
    );
