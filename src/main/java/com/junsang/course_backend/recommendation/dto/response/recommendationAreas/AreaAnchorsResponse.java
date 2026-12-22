package com.junsang.course_backend.recommendation.dto.response.recommendationAreas;

import java.util.List;

public record AreaAnchorsResponse(Long areaId, String areaName, List<Anchor> anchors) {
    public record Anchor(Long placeId, String name, List<AnchorTag> tags, String imageUrl, String description) {}
    public record AnchorTag(String code, String name) {}
}
