package com.sport.service.services.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EventTextDatesTest {
    @ParameterizedTest
    @ValueSource(
            strings = {
                "15 декабря и 17 декабря в 11:00",
                "15 и 17 декабря",
                "15, 17 декабря",
                "15 декабря 2026 и 17 декабря 2026",
                "15.12.2026 и 17.12.2026",
                "2026-12-15 и 2026-12-17",
                "15/12 и 17/12"
            })
    void parsesSeparateDates(String text) {
        assertThat(EventTextDates.parse(text, 2026))
                .containsExactlyInAnyOrder("2026-12-15", "2026-12-17");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "с 15 по 17 декабря",
                "15–17 декабря",
                "с 15 декабря по 17 декабря",
                "15.12.2026–17.12.2026",
                "2026-12-15 — 2026-12-17"
            })
    void expandsOnlyExplicitRanges(String text) {
        assertThat(EventTextDates.parse(text, 2026))
                .containsExactlyInAnyOrder("2026-12-15", "2026-12-16", "2026-12-17");
    }

    @ParameterizedTest
    @ValueSource(strings = {"15, 17 и 20 декабря", "15 декабря, 17 декабря и 20 декабря"})
    void parsesThreeDateList(String text) {
        assertThat(EventTextDates.parse(text, 2026))
                .containsExactlyInAnyOrder("2026-12-15", "2026-12-17", "2026-12-20");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "с 17 по 15 декабря",
                "31 февраля",
                "с 1 января по 31 декабря",
                "пн 10:30–16:00"
            })
    void rejectsInvalidDates(String text) {
        assertThatThrownBy(() -> EventTextDates.parse(text, 2026))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
