package com.junsang.course_backend.recommendation.controller;

import com.junsang.course_backend.recommendation.dto.response.recommendationAreas.AreaAnchorsResponse;
import com.junsang.course_backend.recommendation.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/v1/areas")
@RequiredArgsConstructor
public class AreaAnchorController {
    private final RecommendationService recommendationService;

    @GetMapping("/{areaId}/anchors")
    public AreaAnchorsResponse getAnchors(@PathVariable Long areaId,
            @RequestParam(required = false) List<String> tagCodes) {
        return recommendationService.getAreaAnchors(areaId, tagCodes);
    }
}
