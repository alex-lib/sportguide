package com.sport.service.store.commands.sessions;

import com.sport.service.dto.CoachDto;
import com.sport.service.store.commands.RedisCrud;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CoachSession {
    private static final String KEY_PREFIX = "session:coach:";
    private static final long TTL_SECONDS = 300;
    private final RedisCrud store;

    public CoachDto createSession(Long userId, Long chatId) {
        CoachDto dto = new CoachDto();
        dto.setChatId(chatId);
        save(userId, dto);
        return dto;
    }

    public CoachDto getIfExists(Long userId) {
        return store.get(KEY_PREFIX + userId, CoachDto.class);
    }

    public void save(Long userId, CoachDto dto) {
        store.put(KEY_PREFIX + userId, dto, TTL_SECONDS);
    }

    public void clear(Long userId) {
        store.delete(KEY_PREFIX + userId);
    }
}
