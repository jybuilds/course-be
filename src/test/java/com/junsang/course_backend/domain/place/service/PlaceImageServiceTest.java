package com.junsang.course_backend.domain.place.service;

import com.junsang.course_backend.domain.place.entity.Area;
import com.junsang.course_backend.domain.place.entity.City;
import com.junsang.course_backend.domain.place.entity.Place;
import com.junsang.course_backend.domain.place.repository.PlaceRepository;
import com.junsang.course_backend.global.exception.BusinessException;
import com.junsang.course_backend.global.image.ImageStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PlaceImageServiceTest {
    private final PlaceRepository places = mock(PlaceRepository.class);
    private final ImageStorage storage = mock(ImageStorage.class);
    private final PlaceImageService service = new PlaceImageService(places, storage);
    private final Place place = mock(Place.class);

    @BeforeEach void setup() {
        TransactionSynchronizationManager.initSynchronization();
        when(places.findByIdForImageUpdate(42L)).thenReturn(Optional.of(place));
        when(place.getImageUrls()).thenReturn(List.of());
        when(place.getImageCredits()).thenReturn(Map.of());
    }
    @AfterEach void cleanup() { TransactionSynchronizationManager.clearSynchronization(); }

    @Test void savesUnderNamesAndIdsWithUnsafeCharactersRemoved() throws Exception {
        Area area = mock(Area.class); City city = mock(City.class);
        when(place.getArea()).thenReturn(area); when(place.getName()).thenReturn("어니언/성수");
        when(area.getName()).thenReturn("성수"); when(area.getId()).thenReturn(13L);
        when(area.getCity()).thenReturn(city); when(city.getName()).thenReturn("서울"); when(city.getId()).thenReturn(1L);
        when(storage.getUrl(anyString())).thenAnswer(call -> "/images/" + call.getArgument(0));
        byte[] png = java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");
        var result = service.add(42L, new MockMultipartFile("file", "photo.png", "image/png", png), null);
        assertThat(result.imagePath()).matches("서울-1/성수-13/어니언_성수-42/[0-9a-f-]+\\.png");
        verify(storage).save(eq(result.imagePath()), any());
    }

    @Test void deletesLegacyAndRenamedDirectoryPaths() {
        String legacy = "places/42/old.jpg";
        String renamed = "서울-1/옛지역-13/이전이름-42/new.jpg";
        when(place.getImageUrls()).thenReturn(List.of(legacy, renamed));
        service.delete(42L, legacy);
        service.delete(42L, renamed);
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) synchronization.afterCommit();
        verify(storage).delete(legacy); verify(storage).delete(renamed);
    }

    @Test void rejectsOtherPlaceOrUnregisteredPath() {
        when(place.getImageUrls()).thenReturn(List.of("서울-1/성수-13/다른장소-99/a.jpg"));
        assertThatThrownBy(() -> service.delete(42L, "서울-1/성수-13/다른장소-99/a.jpg")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.delete(42L, "places/42/missing.jpg")).isInstanceOf(BusinessException.class);
        verify(storage, never()).delete(anyString());
    }
}
