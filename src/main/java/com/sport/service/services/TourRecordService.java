package com.sport.service.services;

import com.sport.service.entities.TourRecord;
import com.sport.service.repositories.TooltipRepository;
import com.sport.service.repositories.TourRecordRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class TourRecordService {
    private final TourRecordRepository tourRecordRepository;
    private final TooltipRepository tooltipRepository;

    @Transactional(readOnly = true)
    public int shownRevision(Long subscriberId, String route) {
        return tourRecordRepository.findBySubscriberIdAndRoute(subscriberId, route)
                .map(TourRecord::getShownRevision)
                .orElse(0);
    }

    @Transactional
    public void recordTourShown(Long subscriberId, String route) {
        int latest = tooltipRepository.latestRevision(route);
        TourRecord record = tourRecordRepository.findBySubscriberIdAndRoute(subscriberId, route)
                .orElseGet(() -> TourRecord.builder().subscriberId(subscriberId).route(route).shownRevision(0).build());
        if (record.getShownRevision() >= latest) return;
        record.setShownRevision(latest);
        record.setShowedAt(LocalDateTime.now());
        tourRecordRepository.save(record);
    }
}
