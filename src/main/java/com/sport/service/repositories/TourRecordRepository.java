package com.sport.service.repositories;

import com.sport.service.entities.TourRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TourRecordRepository extends JpaRepository<TourRecord, Long> {

    Optional<TourRecord> findBySubscriberIdAndRoute(Long subscriberId, String route);

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO tour_records (subscriber_id, route, shown_revision, showed_at)
            VALUES (:subscriberId, :route, :revision, LOCALTIMESTAMP)
            ON CONFLICT (subscriber_id, route) DO UPDATE
            SET shown_revision = EXCLUDED.shown_revision, showed_at = EXCLUDED.showed_at
            WHERE tour_records.shown_revision < EXCLUDED.shown_revision
            """)
    void recordShown(@Param("subscriberId") Long subscriberId, @Param("route") String route, @Param("revision") int revision);
}
