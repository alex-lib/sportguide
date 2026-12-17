package com.sport.service.services;

import com.sport.service.entities.TourRecord;
import com.sport.service.repositories.TooltipRepository;
import com.sport.service.repositories.TourRecordRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
        if (latest > 0) tourRecordRepository.recordShown(subscriberId, route, latest);
    }
}
