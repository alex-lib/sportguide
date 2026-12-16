package com.sport.service.repositories;

import com.sport.service.entities.TourRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TourRecordRepository extends JpaRepository<TourRecord, Long> {

    Optional<TourRecord> findBySubscriberIdAndRoute(Long subscriberId, String route);

}