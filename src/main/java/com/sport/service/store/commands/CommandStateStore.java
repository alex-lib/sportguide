package com.sport.service.store.commands;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CommandStateStore {
    private static final long TTL_SECONDS = 300;

    private final RedisCrud store;

    private String cmdKey(Long userId) {
        return "cmd:" + userId;
    }

    public void setCurrentCommand(Long userId, String command) {
        setCurrentCommand(userId, command, TTL_SECONDS);
    }

    public void setCurrentCommand(Long userId, String command, long ttlSeconds) {
        store.put(cmdKey(userId), command, ttlSeconds);
    }

    public String getCurrentCommand(Long userId) {
        return store.get(cmdKey(userId), String.class);
    }

    public void clearCurrentCommand(Long userId) {
        store.delete(cmdKey(userId));
    }
}
