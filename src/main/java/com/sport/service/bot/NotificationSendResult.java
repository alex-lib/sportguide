package com.sport.service.bot;

import java.time.Duration;

public record NotificationSendResult(Status status, Duration retryAfter) {
    public static final Duration DEFAULT_RETRY_DELAY = Duration.ofMinutes(1);

    public enum Status {
        SENT,
        RETRY,
        RATE_LIMITED,
        PERMANENT_FAILURE
    }

    public static NotificationSendResult sent() {
        return new NotificationSendResult(Status.SENT, Duration.ZERO);
    }

    public static NotificationSendResult retry() {
        return new NotificationSendResult(Status.RETRY, DEFAULT_RETRY_DELAY);
    }

    public static NotificationSendResult rateLimited(long seconds) {
        return new NotificationSendResult(
                Status.RATE_LIMITED, Duration.ofSeconds(Math.max(1, seconds)));
    }

    public static NotificationSendResult permanentFailure() {
        return new NotificationSendResult(Status.PERMANENT_FAILURE, Duration.ZERO);
    }
}
