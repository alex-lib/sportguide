package com.sport.service.repositories;

import com.sport.service.entities.EventImportMessage;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventImportMessageRepository extends JpaRepository<EventImportMessage, UUID> {
    @Query(
            value =
                    "SELECT * FROM event_import_messages WHERE id = :id AND queued_at IS NULL "
                            + "FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    Optional<EventImportMessage> findPendingForUpdate(@Param("id") UUID id);

    @Query(
            "select m.id from EventImportMessage m where m.queuedAt is null order by m.createdAt,"
                + " m.id")
    List<UUID> findPendingIds(Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("delete from EventImportMessage m where m.eventId = :eventId and m.queuedAt is null")
    void deletePendingByEventId(@Param("eventId") Long eventId);
}
