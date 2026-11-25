ALTER TABLE places DROP CONSTRAINT ck_places_provider;
ALTER TABLE places ADD CONSTRAINT ck_places_provider
    CHECK (provider IN ('KAKAO', 'NAVER', 'TOUR', 'OPERATOR'));

ALTER TABLE place_collection_temp DROP CONSTRAINT ck_place_collection_temp_provider;
ALTER TABLE place_collection_temp ADD CONSTRAINT ck_place_collection_temp_provider
    CHECK (provider IN ('KAKAO', 'NAVER'));

ALTER TABLE place_collection_temp
    ADD COLUMN naver_name_only_search BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_places_collection_name
    ON places (lower(regexp_replace(normalize(name), '[^[:alnum:]]', '', 'g')));

CREATE INDEX idx_temp_collection_name
    ON place_collection_temp (lower(regexp_replace(normalize(coalesce(
        CASE WHEN naver_matched_at IS NOT NULL THEN nullif(naver_title, '') END, name
    )), '[^[:alnum:]]', '', 'g')))
    WHERE status IN ('PENDING', 'PROCESSING');
