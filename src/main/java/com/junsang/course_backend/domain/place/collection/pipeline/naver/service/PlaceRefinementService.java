package com.junsang.course_backend.domain.place.collection.pipeline.naver.service;

import com.junsang.course_backend.domain.place.collection.budget.CollectionDeferredException;
import com.junsang.course_backend.domain.place.collection.pipeline.support.error.CollectionErrorPolicy;

import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionStep;
import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTemp;
import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTempStatus;
import com.junsang.course_backend.domain.place.collection.entity.PlaceRefinementErrorCode;
import com.junsang.course_backend.domain.place.collection.entity.NaverBlogCollectionStatus;
import com.junsang.course_backend.domain.place.collection.pipeline.naver.dto.PlaceRefinementResponse;
import com.junsang.course_backend.domain.place.collection.pipeline.kakao.entity.PlaceCategoryRule;
import com.junsang.course_backend.domain.place.collection.pipeline.kakao.service.PlaceTypeClassifier;
import com.junsang.course_backend.domain.place.collection.repository.PlaceCollectionTempRepository;
import com.junsang.course_backend.domain.place.entity.PlaceProvider;
import com.junsang.course_backend.domain.place.entity.PlaceType;
import com.junsang.course_backend.global.exception.BusinessException;
import com.junsang.course_backend.infra.naver.NaverBlogClient;
import com.junsang.course_backend.infra.naver.NaverLocalClient;
import com.junsang.course_backend.infra.naver.dto.response.NaverLocalSearchResponse;
import com.junsang.course_backend.infra.naver.dto.response.NaverLocalSearchResponse.NaverLocalItem;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/// Temp 장소를 네이버 지역 검색으로 1차 정제하고 AI 태깅 대기로 전환한다.
@Service
@RequiredArgsConstructor
public class PlaceRefinementService {

    private static final int MAX_BATCH_SIZE = 1_000;
    private static final Pattern NAVER_MEAL_CATEGORY = Pattern.compile(
            "음식점|한식|중식|일식|양식|아시아음식|이탈리아음식|분식|패밀리레스토랑");

    private final PlaceCollectionTempRepository tempRepository;
    private final NaverLocalClient naverLocalClient;
    private final NaverBlogClient naverBlogClient;
    private final NaverPlaceMatcher naverPlaceMatcher;
    private final NaverPlaceNormalizer naverPlaceNormalizer;
    private final NaverSearchUrlCreator naverSearchUrlCreator;
    private final NaverBlogEvidenceFilter naverBlogEvidenceFilter;
    private final NaverRefinementWriter writer;
    private final PlaceTypeClassifier placeTypeClassifier;
    private final NaverRefinementErrorHandler errorHandler;
    private final NaverPlaceAdoption adoption;

    // Temp 한 건을 네이버로 정제하고 결과 상태를 반환한다.
    public PlaceRefinementResponse refine(Long tempId) {
        return refine(tempId, placeTypeClassifier.findActiveRules());
    }

    // 같은 실행에서 조회한 규칙으로 한 Temp의 네이버 정제를 수행한다.
    private PlaceRefinementResponse refine(Long tempId, List<PlaceCategoryRule> rules) {
        var claim = writer.tryStart(tempId);
        PlaceCollectionTemp temp = claim.temp();
        if (!claim.started()) return PlaceRefinementResponse.invalidStep(temp);

        try {
            temp = temp.getProvider() == PlaceProvider.NAVER
                    ? refineNaverSource(tempId, temp)
                    : refineKakaoSource(tempId, temp, rules);
        } catch (CollectionDeferredException waiting) {
            writer.defer(tempId, LocalDateTime.ofInstant(waiting.retryAt(), java.time.ZoneId.systemDefault()));
            throw waiting;
        } catch (RuntimeException exception) {
            temp = errorHandler.handle(tempId, exception);
        }
        return PlaceRefinementResponse.from(temp);
    }

    // 신규 대기·예약된 재시도를 같은 경로로 처리한다.
    public void refinePending(int limit) {
        if (limit < 1 || limit > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("정제 개수는 1 이상 1000 이하여야 합니다.");
        }
        List<Long> targetIds = tempRepository.findNaverTargetIds(
                PlaceCollectionStep.NAVER_ENRICHMENT,
                PlaceCollectionTempStatus.PENDING,
                PlaceCollectionTempStatus.FAILED,
                new java.util.ArrayList<>(CollectionErrorPolicy.NAVER_RETRYABLE),
                LocalDateTime.now(),
                PageRequest.of(0, limit)
        );
        List<PlaceCategoryRule> rules = placeTypeClassifier.findActiveRules();
        for (Long targetId : targetIds) {
            try {
                refine(targetId, rules);
            } catch (CollectionDeferredException waiting) {
                break;
            }
        }
    }

    private PlaceCollectionTemp refineKakaoSource(
            Long tempId, PlaceCollectionTemp temp, List<PlaceCategoryRule> rules
    ) {
        NaverSelection selection = findMatchedPlace(tempId, temp);
        NaverLocalItem item = selection.item();
        String name = naverPlaceNormalizer.cleanTitle(item.title());
        if (selection.independent()) {
            PlaceType type = placeTypeClassifier.classifyAfterNaver(
                    naverDefaultType(item.category()), name, null, item.category(), rules);
            return adoption.reserve(tempId, item, type)
                    .orElseGet(() -> recordPossibleRelocation(tempId, item));
        }
        PlaceType type = placeTypeClassifier.classifyAfterNaver(
                temp.getDefaultPlaceType(), temp.getName(), temp.getKakaoCategoryName(), item.category(), rules);
        return completeEnrichment(tempId, type, name, naverSearchUrlCreator.create(temp.getName(), temp.getAddressName()),
                item.category(), item.address(), item.roadAddress(), temp.getAddressName(), false);
    }

    private PlaceCollectionTemp refineNaverSource(Long tempId, PlaceCollectionTemp temp) {
        return completeEnrichment(tempId, temp.getDefaultPlaceType(), temp.getNaverTitle(), temp.getNaverSearchUrl(),
                temp.getNaverCategoryName(), temp.getNaverAddressName(), temp.getNaverRoadAddressName(),
                temp.getNaverAddressName(), true);
    }

    private PlaceCollectionTemp completeEnrichment(
            Long tempId, PlaceType type, String title, String url, String category, String address,
            String roadAddress, String blogAddress, boolean independent
    ) {
        BlogEvidenceResult blog = findBlogEvidence(title, blogAddress, independent);
        return writer.complete(tempId, type, title, url, category, address, roadAddress,
                blog.value(), blog.status(), blog.errorCode(), blog.errorMessage());
    }

    private PlaceType naverDefaultType(String category) {
        String normalized = naverPlaceNormalizer.normalizeName(category);
        if (normalized.contains("카페") || normalized.contains("베이커리") || normalized.contains("디저트")) {
            return PlaceType.CAFE;
        }
        return NAVER_MEAL_CATEGORY.matcher(normalized).find() ? PlaceType.MEAL : PlaceType.ACTIVITY;
    }

    // 장소명과 동으로 조회한 뒤, 주소를 보완한 검색으로 기존 매칭을 먼저 해결한다.
    private NaverSelection findMatchedPlace(Long tempId, PlaceCollectionTemp temp) {
        String firstQuery = naverSearchUrlCreator.createQuery(temp.getName(), temp.getAddressName());
        boolean differentNameQuery = !temp.getName().equals(firstQuery);
        if (temp.isNaverNameOnlySearch()) {
            if (!differentNameQuery) {
                throw new PlaceRefinementException(PlaceRefinementErrorCode.NAVER_RESULT_NOT_FOUND,
                        "기존 지역 검색에서 상호명 단독 검색도 결과가 없었습니다.");
            }
            return matchByNameOnly(temp);
        }
        NaverLocalSearchResponse first = naverLocalClient.search(firstQuery);
        try {
            return new NaverSelection(naverPlaceMatcher.match(temp, first.items()), false);
        } catch (PlaceRefinementException firstFailure) {
            List<NaverLocalItem> fallback = List.of();
            try {
                fallback = naverLocalClient.search(createAddressQuery(temp)).items();
                return new NaverSelection(naverPlaceMatcher.match(temp, fallback), false);
            } catch (PlaceRefinementException secondFailure) {
                if (firstFailure.getErrorCode() == PlaceRefinementErrorCode.NAVER_PLACE_AMBIGUOUS) throw firstFailure;
                if (secondFailure.getErrorCode() == PlaceRefinementErrorCode.NAVER_PLACE_AMBIGUOUS) throw secondFailure;
                if (firstFailure.getErrorCode() == PlaceRefinementErrorCode.NAVER_RESULT_NOT_FOUND
                        && secondFailure.getErrorCode() == PlaceRefinementErrorCode.NAVER_RESULT_NOT_FOUND) {
                    if (!differentNameQuery) throw secondFailure;
                    writer.useNameOnlySearch(tempId);
                    return matchByNameOnly(temp);
                }
                Map<CandidateKey, NaverLocalItem> candidates = new LinkedHashMap<>();
                addIndependentCandidates(candidates, temp, first.items());
                addIndependentCandidates(candidates, temp, fallback);
                if (candidates.size() == 1) {
                    return new NaverSelection(candidates.values().iterator().next(), true);
                }
                if (candidates.size() > 1) {
                    throw new PlaceRefinementException(PlaceRefinementErrorCode.NAVER_PLACE_AMBIGUOUS,
                            "별도로 정제할 네이버 장소 후보가 여러 개입니다.");
                }
                throw preferredFailure(firstFailure, secondFailure);
            }
        }
    }

    // 검색어만 넓힌 경우 기존 장소와 동일하다고 확인된 후보만 진행한다.
    private NaverSelection matchByNameOnly(PlaceCollectionTemp temp) {
        return new NaverSelection(naverPlaceMatcher.match(temp, naverLocalClient.search(temp.getName()).items()), false);
    }

    private void addIndependentCandidates(
            Map<CandidateKey, NaverLocalItem> candidates, PlaceCollectionTemp temp, List<NaverLocalItem> items
    ) {
        for (NaverLocalItem item : naverPlaceMatcher.independentCandidates(temp, items)) {
            CandidateKey key = new CandidateKey(naverPlaceNormalizer.normalizeName(item.title()),
                    naverPlaceNormalizer.normalizeAddress(item.address()),
                    naverPlaceNormalizer.normalizeAddress(item.roadAddress()), item.mapx(), item.mapy());
            candidates.putIfAbsent(key, item);
        }
    }

    // 이전 또는 다른 지점일 수 있는 네이버 후보를 최종 Place로 만들지 않고 Temp에 남긴다.
    private PlaceCollectionTemp recordPossibleRelocation(Long tempId, NaverLocalItem candidate) {
        return writer.recordPossibleRelocation(
                tempId,
                naverPlaceNormalizer.cleanTitle(candidate.title()),
                naverSearchUrlCreator.create(
                        naverPlaceNormalizer.cleanTitle(candidate.title()), candidate.address()
                ),
                candidate.category(),
                candidate.address(),
                candidate.roadAddress()
        );
    }

    // 지역 검색 성공 후 블로그 보조 자료를 조회하며, 블로그 실패는 정제를 막지 않는다.
    private BlogEvidenceResult findBlogEvidence(String matchedName, String address, boolean independent) {
        try {
            var response = naverBlogClient.search(naverSearchUrlCreator.createQuery(matchedName, address));
            String evidence = independent
                    ? naverBlogEvidenceFilter.filterForPlace(response.items(), matchedName)
                    : naverBlogEvidenceFilter.filter(response.items());
            return evidence.isBlank()
                    ? new BlogEvidenceResult("", NaverBlogCollectionStatus.EMPTY, null, null)
                    : new BlogEvidenceResult(evidence, NaverBlogCollectionStatus.COLLECTED, null, null);
        } catch (BusinessException exception) {
            return new BlogEvidenceResult(
                    "",
                    NaverBlogCollectionStatus.FAILED,
                    errorHandler.classify(exception).code(),
                    errorHandler.classify(exception).message()
            );
        }
    }

    // 첫 검색에 후보가 있었지만 주소가 다르면, 보조 검색의 빈 결과보다 그 실패 원인을 남긴다.
    private PlaceRefinementException preferredFailure(
            PlaceRefinementException firstException,
            PlaceRefinementException secondException
    ) {
        return firstException.getErrorCode() == PlaceRefinementErrorCode.NAVER_RESULT_NOT_FOUND
                ? secondException
                : firstException;
    }

    // 장소명 검색 보완용으로 도로명주소를 우선 붙인 검색어를 만든다.
    private String createAddressQuery(PlaceCollectionTemp temp) {
        String address = firstNonBlank(temp.getRoadAddressName(), temp.getAddressName());
        if (address == null) {
            throw new PlaceRefinementException(
                    PlaceRefinementErrorCode.NAVER_PLACE_NOT_MATCHED,
                    "네이버 검색에 사용할 카카오 주소가 없습니다."
            );
        }
        return temp.getName() + " " + address;
    }

    // 우선값이 비어 있으면 보조값을 반환한다.
    private String firstNonBlank(String preferred, String fallback) {
        return preferred == null || preferred.isBlank() ? fallback : preferred;
    }

    private record NaverSelection(NaverLocalItem item, boolean independent) {
    }

    private record CandidateKey(String name, String address, String roadAddress, String x, String y) {
    }

    private record BlogEvidenceResult(
            String value,
            NaverBlogCollectionStatus status,
            PlaceRefinementErrorCode errorCode,
            String errorMessage
    ) {
    }
}
