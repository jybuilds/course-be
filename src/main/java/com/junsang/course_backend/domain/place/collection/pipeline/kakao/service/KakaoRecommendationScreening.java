package com.junsang.course_backend.domain.place.collection.pipeline.kakao.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

final class KakaoRecommendationScreening {
    private static final Map<String, String> EXCLUDED_CATEGORIES = Map.ofEntries(
            Map.entry("화장실", "RESTROOM"),
            Map.entry("주차장", "PARKING"),
            Map.entry("공영주차장", "PARKING"),
            Map.entry("공항주차장", "PARKING"),
            Map.entry("전기차충전소", "CHARGING_STATION"),
            Map.entry("전기자동차충전소", "CHARGING_STATION"),
            Map.entry("편의점", "CONVENIENCE_STORE"),
            Map.entry("ATM", "ATM"),
            Map.entry("입출구", "ACCESS_POINT"),
            Map.entry("지하철출구", "ACCESS_POINT"),
            Map.entry("교차로", "ROAD_JUNCTION"),
            Map.entry("카셰어링", "CAR_SHARE_POINT"),
            Map.entry("공원관리운영", "ADMIN_OFFICE"),
            Map.entry("건물관리사무소", "ADMIN_OFFICE"),
            Map.entry("노인정,노인회", "ADMIN_OFFICE"),
            Map.entry("매표소", "TICKET_OFFICE"),
            Map.entry("쓰레기,폐기물처리", "WASTE_FACILITY"),
            Map.entry("아파트동", "RESIDENTIAL_BUILDING"),
            Map.entry("부동산중개업", "REAL_ESTATE_OFFICE"),
            Map.entry("주차시설관리", "ADMIN_OFFICE"),
            Map.entry("주유소", "FUEL_STATION"),
            Map.entry("세차장", "CAR_WASH"),
            Map.entry("무인보관함", "STORAGE_LOCKER"),
            Map.entry("고가차도", "ROAD_STRUCTURE")
    );
    private static final Set<String> PARK_OR_INFRASTRUCTURE = Set.of(
            "공원시설물", "도로시설", "놀이터", "공원", "도시근린공원", "어린이공원", "국립공원",
            "도시자연공원", "시민공원", "근린공원", "자연공원", "문화공원", "역사공원",
            "수변공원", "테마공원", "소공원"
    );
    private static final Pattern FACILITY_NAME = Pattern.compile(
            "(?:공중화장실|개방화장실|화장실|(?:공영)?주차장(?:입구|출구)?|전기(?:자동)?차충전소"
                    + "|진출입로|출입구|나들목|계단입구|입구|출구|음수대|안내판|관리사무소)[0-9]*$"
    );

    private KakaoRecommendationScreening() {
    }

    static Optional<String> exclusionReason(String name, String category) {
        if (category == null || category.isBlank()) {
            return Optional.empty();
        }
        boolean infrastructureCategory = false;
        for (String segment : category.split(">")) {
            String compact = segment.replaceAll("\\s+", "");
            String reason = EXCLUDED_CATEGORIES.get(compact);
            if (reason != null) {
                return Optional.of(reason);
            }
            infrastructureCategory |= PARK_OR_INFRASTRUCTURE.contains(compact);
        }
        if (infrastructureCategory && name != null) {
            String normalized = Normalizer.normalize(name, Normalizer.Form.NFC)
                    .toLowerCase(Locale.ROOT)
                    .replaceAll("[^\\p{L}\\p{N}]", "");
            if (FACILITY_NAME.matcher(normalized).find()) {
                return Optional.of("PARK_INFRASTRUCTURE");
            }
        }
        return Optional.empty();
    }
}
