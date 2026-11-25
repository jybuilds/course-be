ALTER TABLE place_collection_temp
    ADD COLUMN screening_reason VARCHAR(100),
    ADD COLUMN merged_into_temp_id BIGINT REFERENCES place_collection_temp(id),
    DROP CONSTRAINT ck_place_collection_temp_status;

ALTER TABLE place_collection_temp
    ADD CONSTRAINT ck_place_collection_temp_status CHECK (
        status IN ('PENDING', 'PROCESSING', 'FAILED', 'COMPLETED', 'EXCLUDED', 'MERGED')
    ),
    ADD CONSTRAINT ck_place_collection_temp_screening CHECK (
        (status IN ('EXCLUDED', 'MERGED')) = (screening_reason IS NOT NULL)
        AND (screening_reason IS NULL OR btrim(screening_reason) <> '')
        AND (status = 'MERGED') = (merged_into_temp_id IS NOT NULL)
        AND (merged_into_temp_id IS NULL OR merged_into_temp_id <> id)
        AND (status NOT IN ('EXCLUDED', 'MERGED') OR next_retry_at IS NULL)
    );

CREATE INDEX idx_place_collection_temp_merged_into
    ON place_collection_temp (merged_into_temp_id)
    WHERE merged_into_temp_id IS NOT NULL;
