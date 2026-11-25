package com.junsang.course_backend.domain.place.collection.entity;

import com.junsang.course_backend.domain.place.entity.Area;
import com.junsang.course_backend.domain.place.entity.PlaceProvider;
import com.junsang.course_backend.domain.place.entity.PlaceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/// 카카오 수집부터 AI 태깅 직전까지 장소 정제 상태와 원본 정보를 보관한다.
@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "place_collection_temp")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class PlaceCollectionTemp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "area_id", nullable = false)
    private Area area;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PlaceProvider provider;

    @Column(name = "provider_place_id", nullable = false, length = 100)
    private String providerPlaceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_place_type", nullable = false, length = 20)
    private PlaceType defaultPlaceType;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "address_name", length = 500)
    private String addressName;

    @Column(name = "road_address_name", length = 500)
    private String roadAddressName;

    @Column(name = "kakao_category_name", length = 500)
    private String kakaoCategoryName;

    @Column(name = "kakao_category_group_code", length = 20)
    private String kakaoCategoryGroupCode;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "kakao_place_url", length = 1000)
    private String kakaoPlaceUrl;

    @Column(length = 50)
    private String phone;

    @Column(name = "naver_title", length = 200)
    private String naverTitle;

    @Column(name = "naver_search_url", length = 1000)
    private String naverSearchUrl;

    @Column(name = "naver_category_name", length = 500)
    private String naverCategoryName;

    @Column(name = "naver_address_name", length = 500)
    private String naverAddressName;

    @Column(name = "naver_road_address_name", length = 500)
    private String naverRoadAddressName;

    @Column(name = "naver_matched_at")
    private LocalDateTime naverMatchedAt;

    @Column(name = "naver_name_only_search", nullable = false)
    private boolean naverNameOnlySearch;

    @Column(name = "naver_blog_evidence", columnDefinition = "TEXT")
    private String naverBlogEvidence;

    @Enumerated(EnumType.STRING)
    @Column(name = "naver_blog_status", length = 20)
    private NaverBlogCollectionStatus naverBlogStatus;

    @Column(name = "naver_blog_error_message", length = 1000)
    private String naverBlogErrorMessage;

    @Enumerated(EnumType.STRING)
    @Column(name = "naver_blog_error_code", length = 100)
    // 블로그는 보조 자료이므로 정제 상태와 분리해 실패 원인만 보관한다.
    private PlaceRefinementErrorCode naverBlogErrorCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "processing_step", nullable = false, length = 30)
    private PlaceCollectionStep processingStep;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PlaceCollectionTempStatus status;

    @Column(name = "screening_reason", length = 100)
    private String screeningReason;

    @Column(name = "merged_into_temp_id")
    private Long mergedIntoTempId;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "next_retry_at")
    private LocalDateTime nextRetryAt;

    @Column(name = "ai_retry_count", nullable = false)
    private int aiRetryCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "error_code", length = 100)
    private PlaceRefinementErrorCode errorCode;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "last_attempt_at")
    private LocalDateTime lastAttemptAt;

    @Column(name = "ai_batch_job_id")
    private Long aiBatchJobId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // 카카오 원본 정보로 네이버 정제 대기 데이터를 생성한다.
    public static PlaceCollectionTemp create(
            Area area,
            PlaceProvider provider,
            String providerPlaceId,
            PlaceType defaultPlaceType,
            String name,
            String addressName,
            String roadAddressName,
            String kakaoCategoryName,
            String kakaoCategoryGroupCode,
            BigDecimal latitude,
            BigDecimal longitude,
            String kakaoPlaceUrl,
            String phone
    ) {
        PlaceCollectionTemp temp = new PlaceCollectionTemp();
        temp.area = area;
        temp.provider = provider;
        temp.providerPlaceId = providerPlaceId;
        temp.defaultPlaceType = defaultPlaceType;
        temp.name = name;
        temp.addressName = addressName;
        temp.roadAddressName = roadAddressName;
        temp.kakaoCategoryName = kakaoCategoryName;
        temp.kakaoCategoryGroupCode = kakaoCategoryGroupCode;
        temp.latitude = latitude;
        temp.longitude = longitude;
        temp.kakaoPlaceUrl = kakaoPlaceUrl;
        temp.phone = phone;
        temp.processingStep = PlaceCollectionStep.NAVER_ENRICHMENT;
        temp.status = PlaceCollectionTempStatus.PENDING;
        return temp;
    }

    public void excludeNewDiscovery(String reason) {
        if (id != null || provider != PlaceProvider.KAKAO || status != PlaceCollectionTempStatus.PENDING
                || processingStep != PlaceCollectionStep.NAVER_ENRICHMENT) {
            throw new IllegalStateException("신규 카카오 수집 장소만 수집 단계에서 제외할 수 있습니다.");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("수집 제외 사유가 필요합니다.");
        }
        status = PlaceCollectionTempStatus.EXCLUDED;
        screeningReason = reason;
    }

    public static PlaceCollectionTemp createNaver(
            Area area, String sourceKey, PlaceType placeType, String title, String address, String roadAddress,
            String category, BigDecimal latitude, BigDecimal longitude, String searchUrl
    ) {
        PlaceCollectionTemp temp = create(area, PlaceProvider.NAVER, sourceKey, placeType, title, address,
                roadAddress, null, null, latitude, longitude, null, null);
        temp.setNaverPlace(title, searchUrl, category, address, roadAddress);
        temp.naverMatchedAt = LocalDateTime.now();
        return temp;
    }

    // 재수집한 카카오 원본만 갱신하고 현재 정제 단계와 상태는 유지한다.
    public void refreshKakao(
            Area area,
            PlaceType defaultPlaceType,
            String name,
            String addressName,
            String roadAddressName,
            String kakaoCategoryName,
            String kakaoCategoryGroupCode,
            BigDecimal latitude,
            BigDecimal longitude,
            String kakaoPlaceUrl,
            String phone
    ) {
        this.area = area;
        if (processingStep == PlaceCollectionStep.NAVER_ENRICHMENT) {
            this.defaultPlaceType = defaultPlaceType;
        }
        this.name = name;
        this.addressName = addressName;
        this.roadAddressName = roadAddressName;
        this.kakaoCategoryName = kakaoCategoryName;
        this.kakaoCategoryGroupCode = kakaoCategoryGroupCode;
        this.latitude = latitude;
        this.longitude = longitude;
        this.kakaoPlaceUrl = kakaoPlaceUrl;
        this.phone = phone;
    }

    // 네이버 정제 요청을 시작하고 시도 횟수와 시각을 기록한다.
    public void startProcessing() {
        requireNaverStep();
        if (status != PlaceCollectionTempStatus.PENDING
                && status != PlaceCollectionTempStatus.FAILED) {
            throw new IllegalStateException("네이버 정제를 시작할 수 없는 상태입니다.");
        }
        status = PlaceCollectionTempStatus.PROCESSING;
        attemptCount++;
        lastAttemptAt = LocalDateTime.now();
        clearError();
    }

    // 재시도나 재시작 뒤에도 이미 결과가 없었던 두 검색을 반복하지 않는다.
    public void useNaverNameOnlySearch() {
        requireNaverStep();
        if (status != PlaceCollectionTempStatus.PROCESSING) {
            throw new IllegalStateException("처리 중인 네이버 장소만 상호명 검색으로 전환할 수 있습니다.");
        }
        naverNameOnlySearch = true;
    }

    // 매칭된 네이버 정보를 저장하고 AI 태깅 대기로 전환한다.
    public void completeNaverEnrichment(
            PlaceType placeType,
            String title,
            String searchUrl,
            String category,
            String address,
            String roadAddress,
            String blogEvidence,
            NaverBlogCollectionStatus blogStatus,
            String blogErrorMessage
    ) {
        completeNaverEnrichment(
                placeType,
                title,
                searchUrl,
                category,
                address,
                roadAddress,
                blogEvidence,
                blogStatus,
                null,
                blogErrorMessage
        );
    }

    // 매칭된 네이버 정보와 1차 Type 후보를 저장하고 AI 태깅 대기로 전환한다.
    public void completeNaverEnrichment(
            PlaceType placeType,
            String title,
            String searchUrl,
            String category,
            String address,
            String roadAddress,
            String blogEvidence,
            NaverBlogCollectionStatus blogStatus,
            PlaceRefinementErrorCode blogErrorCode,
            String blogErrorMessage
    ) {
        requireNaverStep();
        if (status != PlaceCollectionTempStatus.PROCESSING) {
            throw new IllegalStateException("처리 중인 장소만 네이버 정제를 완료할 수 있습니다.");
        }
        setNaverPlace(title, searchUrl, category, address, roadAddress);
        naverBlogEvidence = blogEvidence;
        naverBlogStatus = blogStatus;
        naverBlogErrorCode = blogErrorCode;
        naverBlogErrorMessage = blogErrorMessage;
        naverMatchedAt = LocalDateTime.now();
        defaultPlaceType = placeType;
        processingStep = PlaceCollectionStep.AI_TAGGING;
        status = PlaceCollectionTempStatus.PENDING;
        clearError();
    }

    // 이름·카테고리가 유사하지만 주소가 다른 네이버 후보를 검토용으로 남긴다.
    public void recordPossibleRelocation(
            String title,
            String searchUrl,
            String category,
            String address,
            String roadAddress
    ) {
        requireNaverStep();
        if (status != PlaceCollectionTempStatus.PROCESSING) {
            throw new IllegalStateException("처리 중인 장소만 이전 의심 후보를 기록할 수 있습니다.");
        }
        setNaverPlace(title, searchUrl, category, address, roadAddress);
        fail(
                PlaceRefinementErrorCode.NAVER_POSSIBLE_RELOCATION,
                "이름과 카테고리가 유사하지만 카카오와 네이버 주소가 다릅니다."
        );
    }

    public void completeNaverHandoff(PlaceCollectionTemp naverPlace) {
        requireNaverStep();
        if (status != PlaceCollectionTempStatus.PROCESSING) {
            throw new IllegalStateException("처리 중인 장소만 네이버 원본으로 이관할 수 있습니다.");
        }
        setNaverPlace(naverPlace.naverTitle, naverPlace.naverSearchUrl, naverPlace.naverCategoryName,
                naverPlace.naverAddressName, naverPlace.naverRoadAddressName);
        status = PlaceCollectionTempStatus.COMPLETED;
        clearError();
    }

    private void setNaverPlace(String title, String searchUrl, String category, String address, String roadAddress) {
        naverTitle = title;
        naverSearchUrl = searchUrl;
        naverCategoryName = category;
        naverAddressName = address;
        naverRoadAddressName = roadAddress;
    }

    // AI 태깅을 시작하고 재시도 횟수와 시각을 기록한다.
    public void startAiTagging() {
        requireAiStep();
        if (status != PlaceCollectionTempStatus.PENDING
                && status != PlaceCollectionTempStatus.FAILED) {
            throw new IllegalStateException("AI 태깅을 시작할 수 없는 상태입니다.");
        }
        status = PlaceCollectionTempStatus.PROCESSING;
        attemptCount++;
        lastAttemptAt = LocalDateTime.now();
        clearError();
    }

    // OpenAI Batch Job에 묶인 AI 태깅 대상을 처리 중으로 선점한다.
    public void startAiBatchTagging(Long aiBatchJobId) {
        boolean retrying = status == PlaceCollectionTempStatus.FAILED;
        startAiTagging();
        if (retrying && aiRetryCount < 3) {
            aiRetryCount++;
        }
        this.aiBatchJobId = aiBatchJobId;
    }

    // 최종 Place와 태그 저장이 끝난 데이터를 완료 처리한다.
    public void completeAiTagging() {
        requireAiStep();
        if (status != PlaceCollectionTempStatus.PROCESSING) {
            throw new IllegalStateException("처리 중인 장소만 AI 태깅을 완료할 수 있습니다.");
        }
        status = PlaceCollectionTempStatus.COMPLETED;
        aiRetryCount = 0;
        aiBatchJobId = null;
        clearError();
    }

    // AI가 1차 후보를 검토한 최종 Type을 저장한다.
    public PlaceType applyAiPlaceType(PlaceType placeType) {
        if (placeType == null) {
            throw new IllegalArgumentException("AI PlaceType이 비어 있습니다.");
        }
        defaultPlaceType = placeType;
        return defaultPlaceType;
    }

    // 현재 단계의 실패 원인을 기록하고 재시도 가능한 상태로 남긴다.
    public void fail(PlaceRefinementErrorCode errorCode, String errorMessage) {
        status = PlaceCollectionTempStatus.FAILED;
        aiBatchJobId = null;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        if (processingStep == PlaceCollectionStep.AI_TAGGING) {
            lastAttemptAt = LocalDateTime.now();
        }
    }

    public void scheduleRetry(LocalDateTime nextRetryAt) {
        this.nextRetryAt = nextRetryAt;
    }

    public void deferNaver(LocalDateTime retryAt) {
        requireNaverStep();
        if (status != PlaceCollectionTempStatus.PROCESSING) throw new IllegalStateException("처리 중인 정제만 대기할 수 있습니다.");
        status = PlaceCollectionTempStatus.PENDING;
        attemptCount = Math.max(0, attemptCount - 1);
        nextRetryAt = retryAt;
    }

    // 실패한 현재 단계를 다시 대기 상태로 되돌린다.
    public void retry() {
        if (status != PlaceCollectionTempStatus.FAILED) {
            throw new IllegalStateException("실패한 장소만 재시도할 수 있습니다.");
        }
        status = PlaceCollectionTempStatus.PENDING;
        clearError();
    }

    // 네이버 정제 단계인지 검증한다.
    private void requireNaverStep() {
        if (processingStep != PlaceCollectionStep.NAVER_ENRICHMENT) {
            throw new IllegalStateException("네이버 정제 단계가 아닙니다.");
        }
    }

    // AI 태깅 단계인지 검증한다.
    private void requireAiStep() {
        if (processingStep != PlaceCollectionStep.AI_TAGGING) {
            throw new IllegalStateException("AI 태깅 단계가 아닙니다.");
        }
    }

    // 이전 실패 정보를 제거한다.
    private void clearError() {
        errorCode = null;
        errorMessage = null;
        nextRetryAt = null;
    }

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
