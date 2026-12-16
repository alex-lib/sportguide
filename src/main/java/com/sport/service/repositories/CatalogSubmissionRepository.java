package com.sport.service.repositories;

import com.sport.service.entities.CatalogSubmission;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface CatalogSubmissionRepository extends JpaRepository<CatalogSubmission, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CatalogSubmission> findLockedById(Long id);

    boolean existsBySubscriberIdAndKind(Long subscriberId, CatalogSubmission.Kind kind);

    boolean existsBySubscriberIdAndKindAndPayload(Long subscriberId, CatalogSubmission.Kind kind, String payload);
}
