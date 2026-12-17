package com.sport.service.services;

import com.sport.service.entities.TourRecord;
import java.util.List;
import com.sport.service.repositories.TourRecordRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TourRecordService {
    private final TourRecordRepository tourRecordRepository;
    private static final String ASSISTANT = "/assistant/";
    private static final String DISABLED = ASSISTANT + "disabled";

    @Transactional(readOnly = true)
    public List<String> assistantState(Long subscriberId) {
        return tourRecordRepository.assistantRoutes(subscriberId).stream().map(s -> s.substring(ASSISTANT.length())).toList();
    }

    @Transactional
    public void updateAssistant(Long subscriberId, String action) {
        switch (action) {
            case "reset" -> tourRecordRepository.deleteBySubscriberIdAndRouteStartingWith(subscriberId, ASSISTANT);
            case "enabled" -> tourRecordRepository.deleteBySubscriberIdAndRoute(subscriberId, DISABLED);
            case "disabled", "welcome", "ai", "pack", "prefs", "createevents", "near", "map", "markers",
                 "createtraining", "filters", "chat", "createcoaches", "edit", "settings" ->
                    tourRecordRepository.recordShown(subscriberId, ASSISTANT + action, 1);
            default -> throw new IllegalArgumentException("Неизвестная подсказка.");
        }
    }
}
