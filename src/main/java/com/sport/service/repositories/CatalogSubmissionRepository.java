package com.sport.service.repositories;

import com.sport.service.entities.CatalogSubmission;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;
import java.util.List;

public interface CatalogSubmissionRepository extends JpaRepository<CatalogSubmission, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CatalogSubmission> findLockedById(Long id);

    interface ReviewSummary {
        Long getId();
        Long getCoachId();
        Long getSubscriberId();
        String getPayload();
        boolean isReplacePhoto();
    }

    List<ReviewSummary> findByKindOrderById(CatalogSubmission.Kind kind);

    Optional<CatalogSubmission> findByIdAndKind(Long id, CatalogSubmission.Kind kind);

    boolean existsBySubscriberIdAndKind(Long subscriberId, CatalogSubmission.Kind kind);

    boolean existsBySubscriberIdAndKindAndPayload(Long subscriberId, CatalogSubmission.Kind kind, String payload);
}
