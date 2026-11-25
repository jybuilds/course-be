package com.junsang.course_backend.domain.place.collection.pipeline.kakao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionStep;
import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTemp;
import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTempStatus;
import com.junsang.course_backend.domain.place.entity.PlaceProvider;
import com.junsang.course_backend.domain.place.entity.PlaceType;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class KakaoRecommendationScreeningTest {
    @Test
    void screensExplicitInfrastructureAndConvenienceStores() {
        assertThat(reason("여의도한강공원 화장실", "여행 > 공원시설물")).contains("PARK_INFRASTRUCTURE");
        assertThat(reason("여의도한강공원 1주차장", "교통,수송 > 교통시설 > 주차장")).contains("PARKING");
        assertThat(reason("CU 여의도점", "가정,생활 > 편의점 > CU")).contains("CONVENIENCE_STORE");
        assertThat(reason("별별오일", "교통,수송 > 주유,가스 > 주유소 > 상표")).contains("FUEL_STATION");
    }

    @Test
    void preservesVisitableDestinationsAndAmbiguousNames() {
        assertThat(reason("여의도한강공원", "여행 > 공원")).isEmpty();
        assertThat(reason("여의도한강공원 실내수영장", "여행 > 공원시설물")).isEmpty();
        assertThat(reason("삼각지입구 카페", "음식점 > 카페")).isEmpty();
        assertThat(reason("카페", null)).isEmpty();
    }

    @Test
    void exclusionPreservesProviderIdentityAndPreventsEnrichment() {
        PlaceCollectionTemp temp = PlaceCollectionTemp.create(
                null, PlaceProvider.KAKAO, "123", PlaceType.ACTIVITY, "공원 주차장",
                "지번", null, "교통시설 > 주차장", null, BigDecimal.ONE, BigDecimal.ONE, null, null);
        temp.excludeNewDiscovery("PARKING");

        assertThat(temp.getProviderPlaceId()).isEqualTo("123");
        assertThat(temp.getProcessingStep()).isEqualTo(PlaceCollectionStep.NAVER_ENRICHMENT);
        assertThat(temp.getStatus()).isEqualTo(PlaceCollectionTempStatus.EXCLUDED);
        assertThat(temp.getScreeningReason()).isEqualTo("PARKING");
        assertThat(temp.getNextRetryAt()).isNull();
        assertThatThrownBy(temp::startProcessing).isInstanceOf(IllegalStateException.class);
    }

    private Optional<String> reason(String name, String category) {
        return KakaoRecommendationScreening.exclusionReason(name, category);
    }
}
