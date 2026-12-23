package com.junsang.course_backend.recommendation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.junsang.course_backend.domain.place.entity.Area;
import com.junsang.course_backend.domain.place.entity.AreaTag;
import com.junsang.course_backend.domain.place.entity.Tag;
import com.junsang.course_backend.domain.place.repository.AreaRepository;
import com.junsang.course_backend.domain.place.repository.AreaTagRepository;
import com.junsang.course_backend.domain.place.repository.CityRepository;
import com.junsang.course_backend.domain.place.repository.TagRepository;
import com.junsang.course_backend.recommendation.calculator.AreaRecommendationCalculator;
import com.junsang.course_backend.recommendation.dto.request.RecommendationRequest;
import com.junsang.course_backend.domain.place.repository.PlaceRepository;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RecommendationServiceTest {
    private final AreaTagRepository areaTags = mock(AreaTagRepository.class);
    private final AreaRepository areas = mock(AreaRepository.class);
    private final PlaceRepository places = mock(PlaceRepository.class);
    private final com.junsang.course_backend.global.image.ImageStorage imageStorage = mock(com.junsang.course_backend.global.image.ImageStorage.class);
    private final RecommendationService service = new RecommendationService(
            mock(CityRepository.class), mock(TagRepository.class), areaTags, areas,
            places, new AreaRecommendationCalculator(), imageStorage);

    @Test
    void multiTagLoadsOnceAndGroupsSelectedTagsInCalculatorOrder() {
        Area a = area(1L), b = area(2L);
        List<AreaTag> rows = List.of(row(b, "CAFE", 2), row(a, "CAFE", 1),
                row(b, "SHOPPING", 2), row(a, "SHOPPING", 1));
        when(areaTags.findRankedByCityAndTagCodes(1L, List.of("CAFE", "SHOPPING")))
                .thenReturn(rows);
        when(areas.findByCity_IdAndRankIsNotNullOrderByRankAscIdAsc(eq(1L), any()))
                .thenReturn(List.of());
        var result = service.recommendationAreas(request(List.of("CAFE", "SHOPPING", "GAME")));
        assertThat(result.areas()).extracting(r -> r.areaId()).containsExactly(1L, 2L);
        assertThat(result.areas().getFirst().areaTags()).hasSize(2);
        assertThat(result.areas().getFirst().areaTags()).extracting(tag -> tag.tagCode()).containsExactlyInAnyOrder("CAFE", "SHOPPING");
        verify(areaTags, never()).findRecommendedAnchors(any());
        verify(areaTags, times(1)).findRankedByCityAndTagCodes(1L, List.of("CAFE", "SHOPPING"));
        verify(areaTags, never()).findAllByAreaIds(any());
    }

    @Test
    void supplementsAfterAllTagCandidatesWithoutDuplicatingAreas() {
        Area candidate = area(1L), fallback = area(9L);
        List<AreaTag> rows = List.of(row(candidate, "CAFE", 1));
        when(areaTags.findRankedByCityAndTagCodes(1L, List.of("CAFE", "SHOPPING")))
                .thenReturn(rows);
        when(areas.findByCity_IdAndRankIsNotNullOrderByRankAscIdAsc(eq(1L), any()))
                .thenReturn(List.of(candidate, fallback));
        when(areaTags.findAllForAreasAndTags(List.of(9L), List.of("CAFE", "SHOPPING")))
                .thenReturn(List.of());
        var result = service.recommendationAreas(request(List.of("CAFE", "SHOPPING")));
        assertThat(result.areas()).extracting(r -> r.areaId()).containsExactly(1L, 9L);
        assertThat(result.areas().getLast().areaTags()).isEmpty();
        verify(areaTags).findAllForAreasAndTags(List.of(9L), List.of("CAFE", "SHOPPING"));
    }

    @Test
    void popularRecommendationGroupsAllTagsAndRetainsAreaWithoutTags() {
        Area a = area(1L), b = area(2L);
        when(areas.findByCity_IdAndRankIsNotNullOrderByRankAscIdAsc(eq(1L), any()))
                .thenReturn(List.of(a, b));
        List<AreaTag> rows = List.of(row(a, "CAFE", 1), row(a, "SHOPPING", 1));
        when(areaTags.findAllByAreaIds(List.of(1L, 2L))).thenReturn(rows);
        var result = service.recommendationAreas(request(List.of()));
        assertThat(result.areas()).extracting(r -> r.areaId()).containsExactly(1L, 2L);
        assertThat(result.areas().getFirst().areaTags()).hasSize(2);
        assertThat(result.areas().getLast().areaTags()).isEmpty();
        verify(areaTags, never()).findRankedByCityAndTagCodes(any(), any());
    }

    @Test
    void singleTagKeepsTagRankOrder() {
        Area a = area(1L), b = area(2L);
        List<AreaTag> rows = List.of(row(b, "CAFE", 1), row(a, "CAFE", 2));
        when(areaTags.findRankedAreaTagsByTagCode(eq("CAFE"), eq(1L), any()))
                .thenReturn(rows);
        var result = service.recommendationAreas(request(List.of("CAFE")));
        assertThat(result.areas()).extracting(r -> r.areaId()).containsExactly(2L, 1L);
        verifyNoInteractions(areas);
    }

    @Test
    void returnsCreditForTheDisplayedImage() {
        Area a = area(1L);
        AreaTag tag = row(a, "CAFE", 1);
        Tag anchorTag = tag.getTag();
        long tagId = tag.getId();
        when(anchorTag.isActive()).thenReturn(true);
        when(areas.findById(1L)).thenReturn(java.util.Optional.of(a));
        when(areaTags.findAllByAreaIds(List.of(1L))).thenReturn(List.of(tag));
        var anchor = mock(AreaTagRepository.RecommendedAnchor.class);
        when(anchor.getAreaTagId()).thenReturn(tagId);
        when(anchor.getPlaceId()).thenReturn(42L);
        when(areaTags.findRecommendedAnchors(Set.of(tagId))).thenReturn(List.of(anchor));
        var place = mock(com.junsang.course_backend.domain.place.entity.Place.class);
        var credit = new com.junsang.course_backend.domain.place.entity.PlaceImageCredit("저작자", "제3유형", "https://example.org", false);
        when(place.getId()).thenReturn(42L);
        when(place.getName()).thenReturn("장소");
        when(place.getImageUrls()).thenReturn(List.of("places/42/photo.jpg"));
        when(place.getImageCredits()).thenReturn(java.util.Map.of("places/42/photo.jpg", credit));
        when(places.findAllById(any())).thenReturn(List.of(place));
        when(imageStorage.getUrl("places/42/photo.jpg")).thenReturn("/course/images/places/42/photo.jpg");
        var result = service.getAreaAnchors(1L, List.of("CAFE"));
        assertThat(result.anchors().getFirst().imageCredit()).isEqualTo(credit);
        assertThat(result.anchors().getFirst().imageUrl()).isEqualTo("/course/images/places/42/photo.jpg");
    }

    private RecommendationRequest request(List<String> tags) {
        return new RecommendationRequest(1L, null, null, tags);
    }

    private Area area(Long id) {
        Area area = mock(Area.class);
        when(area.getId()).thenReturn(id);
        when(area.getName()).thenReturn("Area " + id);
        return area;
    }

    private AreaTag row(Area area, String code, int rank) {
        Tag tag = mock(Tag.class);
        when(tag.getCode()).thenReturn(code);
        when(tag.getDisplayName()).thenReturn(code);
        AreaTag row = mock(AreaTag.class);
        when(row.getArea()).thenReturn(area);
        when(row.getTag()).thenReturn(tag);
        when(row.getRecommendationRank()).thenReturn(rank);
        long areaTagId = area.getId() * 2 + ("CAFE".equals(code) ? 0 : 1);
        when(row.getId()).thenReturn(areaTagId);
        return row;
    }
}
