package com.junsang.course_backend.recommendation.controller;

import com.junsang.course_backend.recommendation.dto.request.RecommendationRequest;
import com.junsang.course_backend.recommendation.dto.response.recommendationAreas.RecommendationAreasResponse;
import jakarta.validation.Valid;
import com.junsang.course_backend.recommendation.dto.response.recommendationOptions.RecommendationOptionsResponse;
import com.junsang.course_backend.recommendation.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ResponseEntity;

/// 추천 요청에 사용할 선택지 API다.
@RestController
@RequestMapping("/api/v1/recommendations")
@RequiredArgsConstructor
@Tag(name = "1. 옵션 선택")
public class RecommendationController {
    private final RecommendationService recommendationService;

    // 프론트의 추천 입력 화면에 필요한 선택지를 조회한다.
    @GetMapping("/options")
    @Operation(summary = "추천 입력 선택지 조회", description = "도시, 동행자, 시간대, 태그와 선택 규칙을 조회합니다. 응답의 코드와 도시 ID를 지역 추천 요청에 사용합니다.")
    public ResponseEntity<RecommendationOptionsResponse> getOptions() {
        return ResponseEntity.ok(recommendationService.getOptions());
    }

    // 사용자 추천 입력을 받아 Area를 추천한다.
    @PostMapping("/area")
    @Operation(summary = "사용자 입력 기반 지역 추천", description = "선택한 도시와 태그에 따라 지역을 최대 10개 추천합니다. 태그를 선택하지 않으면 도시 순위 기준으로 추천합니다. 각 지역의 areaId와 areaTags의 tagCode를 앵커 조회에 사용합니다. 앵커는 별도 API에서 조회합니다.")
    public ResponseEntity<RecommendationAreasResponse> recommendArea(
            @Valid @RequestBody RecommendationRequest request
    ) {
        return ResponseEntity.ok(recommendationService.recommendationAreas(request));
    }

}
