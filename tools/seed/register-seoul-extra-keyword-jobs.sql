BEGIN;

-- 같은 스크립트를 재실행해도 프로필과 Job을 중복 등록하지 않는다.
LOCK TABLE place_collection_profiles IN SHARE ROW EXCLUSIVE MODE;
LOCK TABLE place_collection_jobs IN SHARE ROW EXCLUSIVE MODE;

DO $$
BEGIN
    IF CURRENT_TIMESTAMP >= TIMESTAMPTZ '2026-12-18T15:00:00Z' THEN
        RAISE EXCEPTION '서울 추가 키워드 수집 기간이 끝났습니다.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM place_collection_jobs
        WHERE collection_run_key IS DISTINCT FROM 'seoul-extra-keywords-202612'
          AND (status IN ('READY', 'RUNNING') OR (status = 'FAILED' AND next_retry_at IS NOT NULL))
    ) THEN
        RAISE EXCEPTION '기존 카카오 수집 작업이 대기 중입니다.';
    END IF;
END $$;

CREATE TEMP TABLE extra_seoul_keywords (
    code text PRIMARY KEY,
    keyword text NOT NULL,
    place_type text NOT NULL
) ON COMMIT DROP;

INSERT INTO extra_seoul_keywords VALUES
    ('SEOUL_EXTRA_ART_MUSEUM', '미술관', 'ACTIVITY'),
    ('SEOUL_EXTRA_MUSEUM', '박물관', 'ACTIVITY'),
    ('SEOUL_EXTRA_GALLERY', '갤러리', 'ACTIVITY'),
    ('SEOUL_EXTRA_CULTURE_SPACE', '복합문화공간', 'ACTIVITY'),
    ('SEOUL_EXTRA_SMALL_THEATER', '소극장', 'ACTIVITY'),
    ('SEOUL_EXTRA_ART_CINEMA', '아트시네마', 'ACTIVITY'),
    ('SEOUL_EXTRA_OBSERVATORY', '전망대', 'ACTIVITY'),
    ('SEOUL_EXTRA_ARBORETUM', '수목원', 'ACTIVITY'),
    ('SEOUL_EXTRA_BOTANICAL_GARDEN', '식물원', 'ACTIVITY'),
    ('SEOUL_EXTRA_HISTORIC_STREET', '역사문화거리', 'ACTIVITY'),
    ('SEOUL_EXTRA_POTTERY', '도자기체험', 'ACTIVITY'),
    ('SEOUL_EXTRA_PERFUME', '향수공방', 'ACTIVITY'),
    ('SEOUL_EXTRA_RING', '반지만들기', 'ACTIVITY'),
    ('SEOUL_EXTRA_CLIMBING', '실내클라이밍', 'ACTIVITY'),
    ('SEOUL_EXTRA_BOWLING', '볼링장', 'ACTIVITY'),
    ('SEOUL_EXTRA_INDEPENDENT_BOOKSTORE', '독립서점', 'ACTIVITY'),
    ('SEOUL_EXTRA_ACCESSORY_SHOP', '소품샵', 'ACTIVITY'),
    ('SEOUL_EXTRA_RECORD_SHOP', '레코드샵', 'ACTIVITY'),
    ('SEOUL_EXTRA_FLAGSHIP_STORE', '플래그십스토어', 'ACTIVITY'),
    ('SEOUL_EXTRA_DEPARTMENT_STORE', '백화점', 'ACTIVITY'),
    ('SEOUL_EXTRA_BRUNCH', '브런치', 'MEAL'),
    ('SEOUL_EXTRA_TEA_HOUSE', '찻집', 'CAFE'),
    ('SEOUL_EXTRA_ROASTERY', '로스터리', 'CAFE'),
    ('SEOUL_EXTRA_VEGAN', '비건식당', 'MEAL');

-- 일반 초기 수집에 포함하지 않고 이번 Job에만 검색 조건을 복사한다.
INSERT INTO place_collection_profiles (provider, code, name, search_type, query, place_type, is_active)
SELECT 'KAKAO', k.code, k.keyword, 'KEYWORD', k.keyword, k.place_type, false
FROM extra_seoul_keywords k
WHERE NOT EXISTS (
    SELECT 1 FROM place_collection_profiles p
    WHERE p.provider = 'KAKAO' AND p.search_type = 'KEYWORD'
      AND regexp_replace(p.query, '[[:space:]]', '', 'g') = k.keyword
)
ON CONFLICT (provider, code) DO NOTHING;

INSERT INTO place_collection_jobs (
    area_id, collection_profile_id, profile_code, search_type, query, place_type,
    min_latitude, min_longitude, max_latitude, max_longitude, collection_run_key
)
SELECT a.id, p.id, p.code, p.search_type, p.query, p.place_type,
       a.collection_min_latitude, a.collection_min_longitude,
       a.collection_max_latitude, a.collection_max_longitude, 'seoul-extra-keywords-202612'
FROM areas a
JOIN cities c ON c.id = a.city_id AND c.code = 'SEOUL'
CROSS JOIN extra_seoul_keywords k
JOIN place_collection_profiles p ON p.provider = 'KAKAO' AND p.code = k.code
    AND p.query = k.keyword AND p.search_type = 'KEYWORD' AND NOT p.is_active
WHERE NOT EXISTS (
    SELECT 1 FROM place_collection_jobs j
    WHERE j.area_id = a.id AND j.collection_profile_id = p.id
      AND j.parent_job_id IS NULL AND j.collection_run_key = 'seoul-extra-keywords-202612'
)
ORDER BY a.id, p.id;

SELECT COUNT(*) AS jobs, COUNT(DISTINCT area_id) AS areas, COUNT(DISTINCT profile_code) AS keywords
FROM place_collection_jobs
WHERE collection_run_key = 'seoul-extra-keywords-202612' AND parent_job_id IS NULL;

COMMIT;
