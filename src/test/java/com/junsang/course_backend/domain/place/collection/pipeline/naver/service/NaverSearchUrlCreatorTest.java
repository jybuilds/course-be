package com.junsang.course_backend.domain.place.collection.pipeline.naver.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NaverSearchUrlCreatorTest {

    private final NaverSearchUrlCreator creator = new NaverSearchUrlCreator();

    @Test
    void recognizesNaverPlaceDetailsAndDistinguishesSearchLinks() {
        assertThat(creator.isPlaceDetailUrl("https://map.naver.com/p/entry/place/2142819626?placePath=%2Fhome")).isTrue();
        assertThat(creator.isPlaceDetailUrl("https://map.naver.com/v5/entry/place/2142819626")).isTrue();
        assertThat(creator.isPlaceDetailUrl("https://m.place.naver.com/restaurant/36237509/home")).isTrue();
        assertThat(creator.isPlaceDetailUrl(creator.create("창덕공원", "서울 종로구 권농동 41"))).isFalse();
        assertThat(creator.isPlaceDetailUrl("https://map.naver.com.example/p/entry/place/2142819626")).isFalse();
        assertThat(creator.isPlaceDetailUrl("https://map.naver.com/p/entry/place/invalid")).isFalse();
        assertThat(creator.isPlaceDetailUrl(null)).isFalse();
    }

    @Test
    void appendsLocalityOnlyWhenItIsMissingFromPlaceName() {
        assertThat(creator.create("포도앤커피", "서울 마포구 합정동 394-15"))
                .isEqualTo("https://map.naver.com/p/search/%ED%8F%AC%EB%8F%84%EC%95%A4%EC%BB%A4%ED%94%BC%20%ED%95%A9%EC%A0%95%EB%8F%99");
        assertThat(creator.create("노란코끼리 합정점", "서울 마포구 합정동 393-25"))
                .isEqualTo("https://map.naver.com/p/search/%EB%85%B8%EB%9E%80%EC%BD%94%EB%81%BC%EB%A6%AC%20%ED%95%A9%EC%A0%95%EC%A0%90");
    }
}
