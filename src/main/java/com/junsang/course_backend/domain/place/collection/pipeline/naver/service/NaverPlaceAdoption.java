package com.junsang.course_backend.domain.place.collection.pipeline.naver.service;

import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTemp;
import com.junsang.course_backend.domain.place.collection.entity.PlaceCollectionTempStatus;
import com.junsang.course_backend.domain.place.collection.pipeline.kakao.service.LegalDongAreaResolver;
import com.junsang.course_backend.domain.place.collection.repository.PlaceCollectionTempRepository;
import com.junsang.course_backend.domain.place.entity.PlaceProvider;
import com.junsang.course_backend.domain.place.entity.PlaceType;
import com.junsang.course_backend.domain.place.repository.AreaRepository;
import com.junsang.course_backend.infra.naver.dto.response.NaverLocalSearchResponse.NaverLocalItem;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NaverPlaceAdoption {

    private final AreaRepository areas;
    private final LegalDongAreaResolver areaResolver;
    private final PlaceCollectionTempRepository temps;
    private final JdbcTemplate jdbc;
    private final NaverPlaceNormalizer normalizer;
    private final NaverSearchUrlCreator urls;

    @Transactional
    public Optional<PlaceCollectionTemp> reserve(Long sourceId, NaverLocalItem item, PlaceType type) {
        String name = normalizer.cleanTitle(item.title());
        String nameKey = normalizer.normalizeName(name);
        String areaCode = areaResolver.resolveAreaCode(item.address());
        var coords = normalizer.coordinates(item);
        if (areaCode == null || nameKey.isEmpty() || coords.isEmpty()) return Optional.empty();
        var area = areas.findByCode(areaCode);
        if (area.isEmpty()) return Optional.empty();

        String road = normalizer.normalizeAddress(item.roadAddress());
        String address = road.isEmpty() ? normalizer.normalizeAddress(item.address()) : road;
        String sourceKey = UUID.nameUUIDFromBytes((nameKey + "|" + address).getBytes(StandardCharsets.UTF_8)).toString();
        var position = coords.orElseThrow();
        PlaceCollectionTemp candidate = PlaceCollectionTemp.createNaver(area.orElseThrow(), sourceKey, type,
                name, item.address(), item.roadAddress(), item.category(), position.latitude(), position.longitude(),
                urls.create(name, item.address()));

        // Serialize the dedup check and reservation even when two Kakao rows find the same Naver place.
        jdbc.query("select pg_advisory_xact_lock(721803, hashtext(?))", rs -> null, nameKey);
        if (!hasDuplicate(sourceId, item, nameKey)) {
            var previous = temps.findByProviderAndProviderPlaceId(PlaceProvider.NAVER, sourceKey);
            if (previous.isEmpty()) {
                temps.save(candidate);
            } else if (previous.get().getStatus() == PlaceCollectionTempStatus.FAILED) {
                previous.get().retry();
            }
        }
        PlaceCollectionTemp source = temps.findByIdForUpdate(sourceId).orElseThrow();
        source.completeNaverHandoff(candidate);
        return Optional.of(source);
    }

    private boolean hasDuplicate(Long sourceId, NaverLocalItem item, String nameKey) {
        return Boolean.TRUE.equals(jdbc.query("""
                select address_name, road_address_name
                from places
                where lower(regexp_replace(normalize(name), '[^[:alnum:]]', '', 'g')) = ?
                union all
                select coalesce(case when naver_matched_at is not null then nullif(naver_address_name, '') end,
                                address_name),
                       coalesce(case when naver_matched_at is not null then nullif(naver_road_address_name, '') end,
                                road_address_name)
                from place_collection_temp
                where status in ('PENDING', 'PROCESSING') and id <> ?
                  and lower(regexp_replace(normalize(coalesce(
                      case when naver_matched_at is not null then nullif(naver_title, '') end, name
                  )), '[^[:alnum:]]', '', 'g')) = ?
                """, rs -> {
            while (rs.next()) {
                if (sameLocation(item, rs.getString(1), rs.getString(2))) return true;
            }
            return false;
        }, nameKey, sourceId, nameKey));
    }

    private boolean sameLocation(NaverLocalItem item, String address, String roadAddress) {
        if (normalizer.hasAddressNumber(item.roadAddress()) && normalizer.hasAddressNumber(roadAddress)) {
            return normalizer.sameAddress(item.roadAddress(), roadAddress);
        }
        return normalizer.sameAddress(item.address(), address);
    }
}
