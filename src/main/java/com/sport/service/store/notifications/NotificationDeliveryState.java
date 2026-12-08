package com.sport.service.store.notifications;

import lombok.RequiredArgsConstructor;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationDeliveryState {
    private static final String STATE_PREFIX = "notification-delivery:";
    private static final String TELEGRAM_COOLDOWN = STATE_PREFIX + "telegram-cooldown";
    private static final Duration LEASE = Duration.ofMinutes(5);
    private final StringRedisTemplate redis;

    static final DefaultRedisScript<Long> CLAIM =
            new DefaultRedisScript<>(
                    """
local ttl = redis.call('pttl', KEYS[1])
if ttl <= 0 or redis.call('exists', KEYS[3]) == 1 then return 0 end
local result = redis.call('set', KEYS[2], ARGV[1], 'NX', 'PX', math.min(ttl, tonumber(ARGV[2])))
if result then return 1 end
return 0
""",
                    Long.class);

    static final DefaultRedisScript<Long> ACKNOWLEDGE =
            new DefaultRedisScript<>(
                    """
                    if redis.call('get', KEYS[2]) ~= ARGV[1] then return 0 end
                    redis.call('del', KEYS[1], KEYS[2])
                    return 1
                    """,
                    Long.class);

    static final DefaultRedisScript<Long> DEFER =
            new DefaultRedisScript<>(
                    """
                    local delay = tonumber(ARGV[2])
                    if ARGV[3] == '1' and redis.call('pttl', KEYS[3]) < delay then
                        redis.call('set', KEYS[3], 'waiting', 'PX', delay)
                    end
                    if redis.call('get', KEYS[2]) ~= ARGV[1] then return 0 end
                    local ttl = redis.call('pttl', KEYS[1])
                    if ttl > 0 then
                        redis.call('set', KEYS[2], 'waiting', 'PX', math.min(ttl, delay))
                    else
                        redis.call('del', KEYS[2])
                    end
                    return 1
                    """,
                    Long.class);

    public boolean claim(String key, String owner) {
        return Long.valueOf(1)
                .equals(redis.execute(CLAIM, keys(key), owner, Long.toString(LEASE.toMillis())));
    }

    public void acknowledge(String key, String owner) {
        redis.execute(ACKNOWLEDGE, keys(key), owner);
    }

    public void defer(String key, String owner, Duration delay, boolean rateLimited) {
        redis.execute(
                DEFER,
                keys(key),
                owner,
                Long.toString(Math.max(1, delay.toMillis())),
                rateLimited ? "1" : "0");
    }

    private List<String> keys(String key) {
        return List.of(key, STATE_PREFIX + key, TELEGRAM_COOLDOWN);
    }
}
