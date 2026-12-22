package com.junsang.course_backend.recommendation.controller;

import com.junsang.course_backend.recommendation.dto.response.recommendationAreas.AreaAnchorsResponse;
import com.junsang.course_backend.recommendation.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/v1/areas")
@RequiredArgsConstructor
@Tag(name = "2. 앵커 목록 추천")
public class AreaAnchorController {
    private final RecommendationService recommendationService;

    @GetMapping("/{areaId}/anchors")
    @Operation(summary = "지역별 앵커 조회", description = "지역 추천 결과의 areaId와 tagCode로 활성 앵커를 조회합니다. 태그 코드를 생략하면 해당 지역의 모든 활성 태그를 대상으로 합니다. 한 장소가 여러 태그에 연결되어 있으면 한 번 반환하며 tags에 연결된 태그를 담습니다. 각 태그의 장소를 순서대로 번갈아 배치합니다.")
    public AreaAnchorsResponse getAnchors(@Parameter(description = "지역 추천 응답의 areaId", example = "13", required = true) @PathVariable Long areaId,
            @Parameter(description = "조회할 태그 코드. 쉼표로 구분하며 생략하면 전체 활성 태그를 조회합니다.", example = "CAFE,SHOPPING") @RequestParam(required = false) List<String> tagCodes) {
        return recommendationService.getAreaAnchors(areaId, tagCodes);
    }
}
