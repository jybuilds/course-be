package com.junsang.course_backend.domain.place.collection.pipeline.naver.service;

import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTemp;
import com.junsang.course_backend.domain.place.collection.entity.PlaceRefinementErrorCode;
import com.junsang.course_backend.infra.naver.dto.response.NaverLocalSearchResponse.NaverLocalItem;
import com.junsang.course_backend.domain.place.service.PlaceDistanceCalculator;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/// 네이버 지역 검색 후보 중 카카오 장소와 주소가 같은 한 곳을 선택한다.
@Component
@RequiredArgsConstructor
public class NaverPlaceMatcher {

    private static final int SHORT_ADDRESS_MAX_DISTANCE_METERS = 30;
    private static final Set<String> GENERIC_CATEGORIES = Set.of("음식점", "여행", "명소", "가정", "생활", "문화", "예술");
    private static final Pattern CAFE_AND_DESSERT = Pattern.compile("카페|커피|디저트|베이커리|제과|빙수|아이스크림");
    private static final Pattern PARK = Pattern.compile("공원");

    private final NaverPlaceNormalizer normalizer;

    // 도로명주소를 우선 비교하고 지번주소를 보조로 사용해 같은 장소를 고른다.
    public NaverLocalItem match(PlaceCollectionTemp temp, List<NaverLocalItem> items) {
        if (items == null || items.isEmpty()) {
            throw new PlaceRefinementException(
                    PlaceRefinementErrorCode.NAVER_RESULT_NOT_FOUND,
                    "네이버 지역 검색 결과가 없습니다."
            );
        }

        List<NaverLocalItem> compatibleAddresses = items.stream()
                .filter(item -> !conflictingDetailsAtSameBase(temp.getRoadAddressName(), item.roadAddress()))
                .filter(item -> !conflictingDetailsAtSameBase(temp.getAddressName(), item.address()))
                .toList();
        List<NaverLocalItem> roadAddressMatches = compatibleAddresses.stream()
                .filter(item -> normalizer.sameAddress(temp.getRoadAddressName(), item.roadAddress()))
                .toList();
        NaverLocalItem roadAddressMatch = selectPreferred(temp, roadAddressMatches, "도로명주소");
        if (roadAddressMatch != null) {
            return roadAddressMatch;
        }

        List<NaverLocalItem> addressMatches = compatibleAddresses.stream()
                .filter(item -> normalizer.sameAddress(temp.getAddressName(), item.address()))
                .toList();
        NaverLocalItem addressMatch = selectPreferred(temp, addressMatches, "지번주소");
        if (addressMatch != null) {
            return addressMatch;
        }

        NaverLocalItem spellingMatch = selectSingle(compatibleAddresses.stream()
                .filter(item -> sameNumberedAddress(temp, item))
                .filter(item -> matchesNameVariant(temp, item))
                .filter(item -> hasCompatibleCategory(temp, item))
                .toList(), "같은 주소의 유사 상호");
        if (spellingMatch != null) return spellingMatch;

        NaverLocalItem coordinateMatch = selectSingle(items.stream()
                .filter(item -> hasShortAddressMatch(temp, item))
                .toList(), "같은 동의 인접 장소");
        if (coordinateMatch != null) return coordinateMatch;

        throw new PlaceRefinementException(
                PlaceRefinementErrorCode.NAVER_PLACE_NOT_MATCHED,
                "도로명주소 또는 지번주소가 일치하는 네이버 장소가 없습니다."
        );
    }

    // 주소를 공유하지 않아도 상호·업종 근거가 있는 네이버 후보만 별도 채택 대상으로 삼는다.
    List<NaverLocalItem> independentCandidates(PlaceCollectionTemp temp, List<NaverLocalItem> items) {
        if (items == null) return List.of();
        return items.stream()
                .filter(item -> matchesNameVariant(temp, item))
                .filter(item -> hasCompatibleCategory(temp, item))
                .toList();
    }

    private boolean sameNumberedAddress(PlaceCollectionTemp temp, NaverLocalItem item) {
        return sameNumberedAddress(temp.getRoadAddressName(), item.roadAddress())
                || sameNumberedAddress(temp.getAddressName(), item.address());
    }

    private boolean sameNumberedAddress(String left, String right) {
        return normalizer.hasAddressNumber(left) && normalizer.hasAddressNumber(right) && normalizer.sameAddress(left, right);
    }

    private boolean conflictingDetailsAtSameBase(String left, String right) {
        return normalizer.normalizeBaseAddress(left).equals(normalizer.normalizeBaseAddress(right))
                && normalizer.hasConflictingAddressDetail(left, right);
    }

    private boolean hasShortAddressMatch(PlaceCollectionTemp temp, NaverLocalItem item) {
        return !normalizer.hasAddressNumber(item.address())
                && !normalizer.hasAddressNumber(item.roadAddress())
                && normalizer.isLocalityPrefix(item.address(), temp.getAddressName())
                && normalizer.normalizeName(temp.getName()).equals(normalizer.normalizeName(item.title()))
                && hasCompatibleCategory(temp, item)
                && normalizer.coordinates(item)
                        .filter(coords -> PlaceDistanceCalculator.between(temp.getLatitude(), temp.getLongitude(),
                                coords.latitude(), coords.longitude()) <= SHORT_ADDRESS_MAX_DISTANCE_METERS)
                        .isPresent();
    }

    private boolean hasCompatibleCategory(PlaceCollectionTemp temp, NaverLocalItem item) {
        String kakao = temp.getKakaoCategoryName();
        String naver = normalizer.normalizeName(item.category());
        if (kakao == null || naver.isEmpty()) return false;
        return Arrays.stream(kakao.split("[>,]"))
                .map(normalizer::normalizeName)
                .anyMatch(token -> token.length() > 1 && !GENERIC_CATEGORIES.contains(token) && naver.contains(token))
                || CAFE_AND_DESSERT.matcher(kakao).find() && CAFE_AND_DESSERT.matcher(naver).find()
                || PARK.matcher(kakao).find() && PARK.matcher(naver).find();
    }

    private boolean matchesNameVariant(PlaceCollectionTemp temp, NaverLocalItem item) {
        String kakao = normalizer.normalizeName(temp.getName());
        String naver = normalizer.normalizeName(item.title());
        if (kakao.isEmpty() || naver.isEmpty()) return false;
        String shorter = kakao.length() <= naver.length() ? kakao : naver;
        String longer = kakao.length() <= naver.length() ? naver : kakao;
        int prefix = 0;
        while (prefix < shorter.length() && shorter.charAt(prefix) == longer.charAt(prefix)) prefix++;
        return kakao.equals(naver)
                || shorter.length() < longer.length() && prefix >= 3 && shorter.length() - prefix >= 2
                        && longer.endsWith(shorter.substring(prefix))
                || mainBranchMatches(kakao, naver, temp.getAddressName())
                || mainBranchMatches(naver, kakao, temp.getAddressName());
    }

    private boolean mainBranchMatches(String main, String other, String address) {
        if (!main.endsWith("본점") || !other.endsWith("점")) return false;
        String brand = main.substring(0, main.length() - 2);
        if (brand.length() < 3 || !other.startsWith(brand) || other.length() <= brand.length() + 1) return false;
        String locality = other.substring(brand.length(), other.length() - 1);
        return address != null && Arrays.stream(address.split("\\s+"))
                .anyMatch(token -> token.matches(Pattern.quote(locality) + "동(?:[0-9]+가)?"));
    }

    // 같은 주소 후보는 상호명, 카테고리 순으로 좁히고 끝까지 하나가 아니면 선택하지 않는다.
    private NaverLocalItem selectPreferred(
            PlaceCollectionTemp temp,
            List<NaverLocalItem> addressMatches,
            String condition
    ) {
        List<NaverLocalItem> nameMatches = addressMatches.stream()
                .filter(item -> hasSimilarName(temp, item))
                .toList();
        if (nameMatches.size() == 1) {
            return nameMatches.getFirst();
        }
        if (nameMatches.size() > 1) {
            NaverLocalItem categoryMatch = selectSingle(
                    nameMatches.stream().filter(item -> hasMatchingCategory(temp, item)).toList(),
                    condition + "·카테고리"
            );
            if (categoryMatch != null) {
                return categoryMatch;
            }
            return selectSingle(nameMatches, condition);
        }
        return null;
    }

    // 카카오와 네이버 상세 카테고리의 공통 항목이 하나라도 있는지 확인한다.
    private boolean hasMatchingCategory(PlaceCollectionTemp temp, NaverLocalItem item) {
        String kakaoCategory = temp.getKakaoCategoryName();
        String naverCategory = normalizer.normalizeName(item.category());
        return kakaoCategory != null && !kakaoCategory.isBlank()
                && !naverCategory.isEmpty()
                && Arrays.stream(kakaoCategory.split("[>,]"))
                .map(normalizer::normalizeName)
                .filter(token -> token.length() > 1)
                .anyMatch(naverCategory::contains);
    }

    // 공백·특수문자·지점 표기 차이를 허용해 장소명이 유사한지 확인한다.
    private boolean hasSimilarName(PlaceCollectionTemp temp, NaverLocalItem item) {
        String kakaoName = removeBranchSuffix(normalizer.normalizeName(temp.getName()));
        String naverName = removeBranchSuffix(normalizer.normalizeName(item.title()));
        return !kakaoName.isEmpty() && !naverName.isEmpty()
                && (kakaoName.equals(naverName)
                || kakaoName.contains(naverName)
                || naverName.contains(kakaoName));
    }

    // 지점 표기인 이름 끝의 '점'은 비교에서만 제거한다.
    private String removeBranchSuffix(String value) {
        return value.endsWith("점") ? value.substring(0, value.length() - 1) : value;
    }

    // 조건을 만족한 후보가 하나면 반환하고 여러 개면 자동 선택하지 않는다.
    private NaverLocalItem selectSingle(List<NaverLocalItem> matches, String condition) {
        if (matches.isEmpty()) {
            return null;
        }
        if (matches.size() == 1) {
            return matches.getFirst();
        }
        throw new PlaceRefinementException(
                PlaceRefinementErrorCode.NAVER_PLACE_AMBIGUOUS,
                condition + "이 같은 네이버 장소 후보가 여러 개입니다."
        );
    }
}
