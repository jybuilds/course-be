package com.junsang.course_backend.recommendation.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import com.junsang.course_backend.domain.course.entity.CompanionType;
import com.junsang.course_backend.domain.course.entity.TimeSlot;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.UniqueElements;

import java.util.List;

/// 추천 흐름에서 사용하는 사용자 선택 입력이다.
public record RecommendationRequest(
        @Schema(description = "선택지 API에서 조회한 도시 ID", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "지역은 필수입니다.")
        Long cityId,

        @Schema(description = "선택지 API의 동행자 코드", example = "FRIEND", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "동행자 유형은 필수입니다.")
        CompanionType companionType,

        @Schema(description = "선택지 API의 시간대 코드", example = "MORNING", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "시간대는 필수입니다.")
        TimeSlot timeSlot,

        @Schema(description = "선택한 태그 코드. 최대 15개이며 중복할 수 없습니다. 선택하지 않으면 빈 배열을 전달합니다.", example = "[\"CAFE\", \"SHOPPING\"]", requiredMode = Schema.RequiredMode.REQUIRED)
        @Size(max = 15, message = "태그는 최대 15개까지 선택할 수 있습니다.")
        @UniqueElements(message = "같은 태그를 중복 선택할 수 없습니다.")
        List<@NotBlank(message = "태그 코드는 비어 있을 수 없습니다.") String> tagCodes
) {
}
