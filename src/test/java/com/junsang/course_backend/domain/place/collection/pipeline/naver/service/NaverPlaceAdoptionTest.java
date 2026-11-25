package com.junsang.course_backend.domain.place.collection.pipeline.naver.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionStep;
import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTemp;
import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTempStatus;
import com.junsang.course_backend.domain.place.collection.repository.PlaceCollectionTempRepository;
import com.junsang.course_backend.domain.place.entity.PlaceProvider;
import com.junsang.course_backend.domain.place.entity.PlaceType;
import com.junsang.course_backend.domain.place.repository.AreaRepository;
import com.junsang.course_backend.infra.naver.dto.response.NaverLocalSearchResponse.NaverLocalItem;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class NaverPlaceAdoptionTest {

    @Autowired private NaverPlaceAdoption adoption;
    @Autowired private AreaRepository areas;
    @Autowired private PlaceCollectionTempRepository temps;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void reservesOneNaverTempForTwoKakaoSourcesAndKeepsSourceData() {
        var first = source("naver-adoption-test-1");
        var second = source("naver-adoption-test-2");
        var item = candidate("정제테스트 카페");

        assertThat(adoption.reserve(first.getId(), item, PlaceType.CAFE)).isPresent();
        assertThat(adoption.reserve(second.getId(), item, PlaceType.CAFE)).isPresent();
        assertThat(first.getStatus()).isEqualTo(PlaceCollectionTempStatus.COMPLETED);
        assertThat(second.getStatus()).isEqualTo(PlaceCollectionTempStatus.COMPLETED);
        assertThat(first.getName()).isEqualTo("카카오 정제테스트 카페");
        assertThat(first.getAddressName()).isEqualTo("서울 마포구 합정동 10");

        var children = jdbc.queryForList("""
                select name, area_id, kakao_category_name, kakao_place_url, phone, processing_step, status
                from place_collection_temp where provider = 'NAVER' and name = ?
                """, item.title());
        assertThat(children).singleElement().satisfies(child -> {
            assertThat(child.get("area_id")).isEqualTo(areas.findByCode("SEOUL_SEONGSU").orElseThrow().getId());
            assertThat(child.get("status")).isEqualTo("PENDING");
            assertThat(child.get("processing_step")).isEqualTo(PlaceCollectionStep.NAVER_ENRICHMENT.name());
            assertThat(child.get("kakao_category_name")).isNull();
            assertThat(child.get("kakao_place_url")).isNull();
            assertThat(child.get("phone")).isNull();
        });
    }

    @Test
    void detectsExistingPlaceByNormalizedNameAndAddressAcrossProviders() {
        var source = source("naver-adoption-existing-place");
        var item = candidate("기존Place 카페");
        jdbc.update("""
                insert into places(provider, provider_place_id, area_id, place_type, name, address_name,
                                   road_address_name, latitude, longitude)
                values ('NAVER', 'naver-adoption-existing-place', ?, 'CAFE', ?, ?, ?, 37.54, 127.05)
                """, areas.findByCode("SEOUL_SEONGSU").orElseThrow().getId(),
                "기존PLACE카페", "서울 성동구 성수동2가 315-22", "서울 성동구 아차산로 100");

        assertThat(adoption.reserve(source.getId(), item, PlaceType.CAFE)).isPresent();

        assertThat(source.getStatus()).isEqualTo(PlaceCollectionTempStatus.COMPLETED);
        assertThat(jdbc.queryForObject("""
                select count(*) from place_collection_temp where provider='NAVER' and name=?
                """, Integer.class, item.title())).isZero();
    }

    private PlaceCollectionTemp source(String key) {
        var temp = PlaceCollectionTemp.create(areas.findByCode("SEOUL_SANGSU_HAPJEONG_MANGWON").orElseThrow(),
                PlaceProvider.KAKAO, key, PlaceType.CAFE, "카카오 정제테스트 카페", "서울 마포구 합정동 10",
                "서울 마포구 포은로 10", "카카오 카페", "CE7", new BigDecimal("37.55"),
                new BigDecimal("126.91"), "https://place.map.kakao.com/123", "020000000");
        temp.startProcessing();
        return temps.saveAndFlush(temp);
    }

    private NaverLocalItem candidate(String name) {
        return new NaverLocalItem(name, "", "카페,디저트", "", "",
                "서울특별시 성동구 성수동2가 315-22 1층", "서울특별시 성동구 아차산로 100 1층",
                "1270500000", "375400000");
    }
}
