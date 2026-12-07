package com.junsang.course_backend.domain.place.collection.pipeline.kakao.repository;

import com.junsang.course_backend.domain.place.collection.pipeline.kakao.entity.PlaceCollectionJob;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlaceCollectionJobRepository extends JpaRepository<PlaceCollectionJob, Long> {

    List<PlaceCollectionJob> findByAreaIdAndParentJobIsNullOrderByIdAsc(Long areaId);
    List<PlaceCollectionJob> findByParentJobIdOrderByIdAsc(Long parentId);

    String WITHIN_RUN_WINDOW = "(collection_run_key IS DISTINCT FROM '"
            + PlaceCollectionJob.SEOUL_KEYWORD_RUN + "' OR CURRENT_TIMESTAMP < CAST('"
            + PlaceCollectionJob.SEOUL_KEYWORD_END + "' AS timestamptz))";

    @Query(value = "SELECT EXISTS (SELECT 1 FROM place_collection_jobs "
            + "WHERE status IN ('READY', 'RUNNING') AND " + WITHIN_RUN_WINDOW + ")", nativeQuery = true)
    boolean existsOpenJobs();

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select job from PlaceCollectionJob job where job.id = :id")
    java.util.Optional<PlaceCollectionJob> findByIdForUpdate(@Param("id") Long id);

    @Query(value = "SELECT * FROM place_collection_jobs WHERE " + WITHIN_RUN_WINDOW
            + " AND ((status = 'READY' AND (next_retry_at IS NULL OR next_retry_at <= :now))"
            + " OR (status = 'FAILED' AND next_retry_at <= :now)) ORDER BY id", nativeQuery = true)
    List<PlaceCollectionJob> findRunnable(@Param("now") java.time.LocalDateTime now,
            org.springframework.data.domain.Pageable page);

}
