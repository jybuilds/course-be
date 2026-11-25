package com.junsang.course_backend.domain.place.collection.pipeline.naver.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.junsang.course_backend.domain.place.entity.Area;
import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionStep;
import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTemp;
import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTempStatus;
import com.junsang.course_backend.domain.place.collection.entity.PlaceRefinementErrorCode;
import com.junsang.course_backend.domain.place.collection.entity.NaverBlogCollectionStatus;
import com.junsang.course_backend.domain.place.collection.pipeline.kakao.repository.PlaceCategoryRuleRepository;
import com.junsang.course_backend.domain.place.collection.pipeline.kakao.service.PlaceTypeClassifier;
import com.junsang.course_backend.domain.place.collection.pipeline.naver.dto.PlaceRefinementResponse;
import com.junsang.course_backend.domain.place.entity.PlaceProvider;
import com.junsang.course_backend.domain.place.entity.PlaceType;
import com.junsang.course_backend.domain.place.collection.repository.PlaceCollectionTempRepository;
import com.junsang.course_backend.global.exception.BusinessException;
import com.junsang.course_backend.global.exception.ErrorCode;
import com.junsang.course_backend.infra.naver.NaverBlogClient;
import com.junsang.course_backend.infra.naver.NaverLocalClient;
import com.junsang.course_backend.infra.naver.dto.response.NaverBlogSearchResponse;
import com.junsang.course_backend.infra.naver.dto.response.NaverBlogSearchResponse.NaverBlogItem;
import com.junsang.course_backend.infra.naver.dto.response.NaverLocalSearchResponse;
import com.junsang.course_backend.infra.naver.dto.response.NaverLocalSearchResponse.NaverLocalItem;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.ArgumentMatchers.anyString;
import org.springframework.web.client.RestClientResponseException;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.ParameterizedTest;

class PlaceRefinementServiceTest {

    @ParameterizedTest
    @CsvSource({
            "401,NAVER_API_AUTH_FAILED",
            "403,NAVER_API_AUTH_FAILED",
            "429,NAVER_API_RATE_LIMITED",
            "503,NAVER_API_TEMPORARY_FAILURE",
            "400,NAVER_API_INVALID_REQUEST"
    })
    void distinguishesNaverHttpFailures(int status, PlaceRefinementErrorCode expected) {
        PlaceCollectionTempRepository repository = mock(PlaceCollectionTempRepository.class);
        NaverLocalClient client = mock(NaverLocalClient.class);
        PlaceCollectionTemp temp = createTemp();
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(temp));
        var cause = new RestClientResponseException(
                "provider error", status, "", null, null, null
        );
        when(client.search(anyString())).thenThrow(
                new BusinessException(ErrorCode.NAVER_LOCAL_API_REQUEST_FAILED, cause)
        );

        createService(repository, client, mock(NaverBlogClient.class)).refine(1L);

        assertThat(temp.getStatus()).isEqualTo(PlaceCollectionTempStatus.FAILED);
        assertThat(temp.getErrorCode()).isEqualTo(expected);
    }

    @Test
    void leavesAlreadyClaimedTempProcessing() {
        PlaceCollectionTempRepository repository = mock(PlaceCollectionTempRepository.class);
        NaverLocalClient client = mock(NaverLocalClient.class);
        PlaceCollectionTemp claimed = createTemp();
        claimed.startProcessing();
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(claimed));

        assertThat(createService(repository, client, mock(NaverBlogClient.class)).refine(1L).success())
                .isFalse();

        assertThat(claimed.getStatus()).isEqualTo(PlaceCollectionTempStatus.PROCESSING);
        verifyNoInteractions(client);
    }


    @Test
    void enrichesTempWithMatchedNaverPlace() {
        PlaceCollectionTempRepository repository = mock(PlaceCollectionTempRepository.class);
        NaverLocalClient client = mock(NaverLocalClient.class);
        NaverBlogClient blogClient = mock(NaverBlogClient.class);
        PlaceRefinementService service = createService(repository, client, blogClient);
        PlaceCollectionTemp temp = createTemp();
        NaverLocalItem matched = new NaverLocalItem(
                "<b>성심당</b> 본점",
                "https://example.com",
                "카페,디저트>베이커리",
                "",
                "",
                "대전광역시 중구 은행동 145",
                "대전광역시 중구 대종로480번길 15",
                "1274277000",
                "363275000"
        );
        NaverLocalItem differentAddress = new NaverLocalItem(
                "성심당 본점",
                "",
                "카페,디저트>베이커리",
                "",
                "",
                "대전광역시 중구 오류동 1",
                "대전광역시 중구 오류로 1",
                "1274277000",
                "363275000"
        );
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(temp));
        when(repository.save(temp)).thenReturn(temp);
        when(client.search("성심당 본점 은행동"))
                .thenReturn(new NaverLocalSearchResponse("", 1, 1, 1, List.of(differentAddress)));
        when(client.search("성심당 본점 대전 중구 대종로480번길 15"))
                .thenReturn(new NaverLocalSearchResponse("", 1, 1, 1, List.of(matched)));
        when(blogClient.search("성심당 본점 은행동"))
                .thenReturn(new NaverBlogSearchResponse(
                        "", 1, 1, 1,
                        List.of(new NaverBlogItem("<b>성심당 본점</b> 후기", "대전 빵집 방문", "20260831"))
                ));

        PlaceRefinementResponse response = service.refine(1L);

        assertThat(response.success()).isTrue();
        assertThat(temp.getNaverTitle()).isEqualTo("성심당 본점");
        assertThat(temp.getNaverSearchUrl())
                .isEqualTo("https://map.naver.com/p/search/%EC%84%B1%EC%8B%AC%EB%8B%B9%20%EB%B3%B8%EC%A0%90%20%EC%9D%80%ED%96%89%EB%8F%99");
        assertThat(temp.getProcessingStep()).isEqualTo(PlaceCollectionStep.AI_TAGGING);
        assertThat(temp.getStatus()).isEqualTo(PlaceCollectionTempStatus.PENDING);
        assertThat(temp.getNaverBlogEvidence()).contains("성심당 본점 후기");
        assertThat(temp.getNaverBlogStatus()).isEqualTo(NaverBlogCollectionStatus.COLLECTED);
        verify(client).search("성심당 본점 은행동");
        verify(client).search("성심당 본점 대전 중구 대종로480번길 15");
        verify(blogClient).search("성심당 본점 은행동");
    }

    @Test
    void recordsPossibleRelocationWhenNameAndCategoryMatchButAddressDiffers() {
        PlaceCollectionTempRepository repository = mock(PlaceCollectionTempRepository.class);
        NaverLocalClient client = mock(NaverLocalClient.class);
        NaverBlogClient blogClient = mock(NaverBlogClient.class);
        PlaceCollectionTemp temp = createTemp();
        NaverLocalItem differentAddress = new NaverLocalItem(
                "성심당 본점",
                "",
                "카페,디저트>베이커리",
                "",
                "",
                "대전광역시 중구 오류동 1",
                "대전광역시 중구 오류로 1",
                "1274277000",
                "363275000"
        );
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(temp));
        when(repository.save(temp)).thenReturn(temp);
        when(client.search("성심당 본점 은행동"))
                .thenReturn(new NaverLocalSearchResponse("", 1, 1, 1, List.of(differentAddress)));
        when(client.search("성심당 본점 대전 중구 대종로480번길 15"))
                .thenReturn(new NaverLocalSearchResponse("", 0, 1, 1, List.of()));

        PlaceRefinementResponse response = createService(repository, client, blogClient).refine(1L);

        assertThat(response.errorCode()).isEqualTo(PlaceRefinementErrorCode.NAVER_POSSIBLE_RELOCATION);
        assertThat(temp.getNaverRoadAddressName()).isEqualTo("대전광역시 중구 오류로 1");
    }

    @Test
    void completesLocalEnrichmentWhenBlogSearchFails() {
        PlaceCollectionTempRepository repository = mock(PlaceCollectionTempRepository.class);
        NaverLocalClient localClient = mock(NaverLocalClient.class);
        NaverBlogClient blogClient = mock(NaverBlogClient.class);
        PlaceCollectionTemp temp = createTemp();
        NaverLocalItem matched = new NaverLocalItem(
                "성심당 본점", "", "카페,디저트>베이커리", "", "",
                "대전광역시 중구 은행동 145", "대전광역시 중구 대종로480번길 15", "", ""
        );
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(temp));
        when(localClient.search("성심당 본점 은행동"))
                .thenReturn(new NaverLocalSearchResponse("", 1, 1, 1, List.of(matched)));
        when(blogClient.search("성심당 본점 은행동"))
                .thenThrow(new BusinessException(ErrorCode.NAVER_BLOG_API_REQUEST_FAILED));

        PlaceRefinementResponse response = createService(repository, localClient, blogClient).refine(1L);

        assertThat(response.success()).isTrue();
        assertThat(temp.getNaverBlogEvidence()).isEmpty();
        assertThat(temp.getNaverBlogStatus()).isEqualTo(NaverBlogCollectionStatus.FAILED);
        assertThat(temp.getNaverBlogErrorMessage()).isEqualTo("외부 API 오류: NAVER_BLOG_API_REQUEST_FAILED");
        assertThat(temp.getProcessingStep()).isEqualTo(PlaceCollectionStep.AI_TAGGING);
    }

    @Test
    void collectsOnlyNaverBlogEvidenceForPreviouslyAdoptedPlace() {
        var repository = mock(PlaceCollectionTempRepository.class);
        var local = mock(NaverLocalClient.class);
        var blog = mock(NaverBlogClient.class);
        var temp = PlaceCollectionTemp.createNaver(mock(Area.class), "naver-key", PlaceType.CAFE,
                "테스트카페", "서울 마포구 합정동 12", "서울 마포구 포은로 12", "카페,디저트",
                new BigDecimal("37.55"), new BigDecimal("126.91"), "https://map.naver.com/p/search/test");
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(temp));
        when(blog.search("테스트카페 합정동")).thenReturn(new NaverBlogSearchResponse("", 2, 1, 2, List.of(
                new NaverBlogItem("테스트 카페 방문", "커피 후기", "20261123"),
                new NaverBlogItem("합정동 타 매장", "다른 가게 소개", "20261123")
        )));

        assertThat(createService(repository, local, blog).refine(1L).success()).isTrue();
        verifyNoInteractions(local);
        verify(blog).search("테스트카페 합정동");
        assertThat(temp.getProvider()).isEqualTo(PlaceProvider.NAVER);
        assertThat(temp.getKakaoCategoryName()).isNull();
        assertThat(temp.getKakaoPlaceUrl()).isNull();
        assertThat(temp.getPhone()).isNull();
        assertThat(temp.getNaverBlogEvidence()).contains("테스트 카페 방문").doesNotContain("타 매장");
    }

    @Test
    void triesNameOnlyAfterBothAddressQueriesReturnNoCandidates() {
        var repository = mock(PlaceCollectionTempRepository.class);
        var local = mock(NaverLocalClient.class);
        var blog = mock(NaverBlogClient.class);
        var temp = createTemp();
        var empty = new NaverLocalSearchResponse("", 0, 1, 0, List.of());
        var matched = new NaverLocalItem("성심당 본점", "", "카페,디저트>베이커리", "", "",
                "대전광역시 중구 은행동 145", "대전광역시 중구 대종로480번길 15", "", "");
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(temp));
        when(local.search("성심당 본점 은행동")).thenReturn(empty);
        when(local.search("성심당 본점 대전 중구 대종로480번길 15")).thenReturn(empty);
        when(local.search("성심당 본점")).thenReturn(new NaverLocalSearchResponse("", 1, 1, 1, List.of(matched)));
        when(blog.search("성심당 본점 은행동")).thenReturn(new NaverBlogSearchResponse("", 0, 1, 0, List.of()));

        assertThat(createService(repository, local, blog).refine(1L).success()).isTrue();

        var sequence = inOrder(local);
        sequence.verify(local).search("성심당 본점 은행동");
        sequence.verify(local).search("성심당 본점 대전 중구 대종로480번길 15");
        sequence.verify(local).search("성심당 본점");
        sequence.verifyNoMoreInteractions();
        assertThat(temp.isNaverNameOnlySearch()).isTrue();
    }

    @Test
    void doesNotRepeatNameOnlyWhenItWasAlreadyTheFirstQuery() {
        var repository = mock(PlaceCollectionTempRepository.class);
        var local = mock(NaverLocalClient.class);
        var temp = createTemp("은행동성심당");
        var empty = new NaverLocalSearchResponse("", 0, 1, 0, List.of());
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(temp));
        when(local.search(anyString())).thenReturn(empty);

        assertThat(createService(repository, local, mock(NaverBlogClient.class)).refine(1L).errorCode())
                .isEqualTo(PlaceRefinementErrorCode.NAVER_RESULT_NOT_FOUND);
        verify(local).search("은행동성심당");
        verify(local).search("은행동성심당 대전 중구 대종로480번길 15");
        verifyNoMoreInteractions(local);
    }

    @Test
    void resumedNameOnlySearchDoesNotRepeatAddressQueriesOrAdoptAnotherBranch() {
        var repository = mock(PlaceCollectionTempRepository.class);
        var local = mock(NaverLocalClient.class);
        var blog = mock(NaverBlogClient.class);
        var temp = createTemp();
        temp.startProcessing();
        temp.useNaverNameOnlySearch();
        temp.deferNaver(null);
        var otherBranch = new NaverLocalItem("성심당 본점", "", "카페,디저트>베이커리", "", "",
                "대전광역시 중구 오류동 1", "대전광역시 중구 오류로 1", "", "");
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(temp));
        when(local.search("성심당 본점")).thenReturn(new NaverLocalSearchResponse("", 1, 1, 1, List.of(otherBranch)));

        assertThat(createService(repository, local, blog).refine(1L).errorCode())
                .isEqualTo(PlaceRefinementErrorCode.NAVER_PLACE_NOT_MATCHED);
        verify(local).search("성심당 본점");
        verifyNoMoreInteractions(local);
        verifyNoInteractions(blog);
    }

    private PlaceRefinementService createService(
            PlaceCollectionTempRepository repository,
            NaverLocalClient client,
            NaverBlogClient blogClient
    ) {
        NaverPlaceNormalizer normalizer = new NaverPlaceNormalizer();
        PlaceCategoryRuleRepository ruleRepository = mock(PlaceCategoryRuleRepository.class);
        when(ruleRepository.findByIsActiveTrueOrderByPriorityDescIdAsc()).thenReturn(List.of());
        return new PlaceRefinementService(
                repository,
                client,
                blogClient,
                new NaverPlaceMatcher(normalizer),
                normalizer,
                new NaverSearchUrlCreator(),
                new NaverBlogEvidenceFilter(),
                new NaverRefinementWriter(repository),
                new PlaceTypeClassifier(ruleRepository),
                new NaverRefinementErrorHandler(new NaverRefinementWriter(repository)),
                mock(NaverPlaceAdoption.class)
        );
    }

    private PlaceCollectionTemp createTemp() {
        return createTemp("성심당 본점");
    }

    private PlaceCollectionTemp createTemp(String name) {
        return PlaceCollectionTemp.create(
                mock(Area.class),
                PlaceProvider.KAKAO,
                "1",
                PlaceType.CAFE,
                name,
                "대전 중구 은행동 145",
                "대전 중구 대종로480번길 15",
                "카페",
                "CE7",
                new BigDecimal("36.3275000"),
                new BigDecimal("127.4277000"),
                "https://place.map.kakao.com/1",
                "042-000-0000"
        );
    }
}
