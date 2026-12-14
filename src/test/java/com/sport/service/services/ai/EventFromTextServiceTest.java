package com.sport.service.services.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sport.service.configurations.LocationProperties;
import com.sport.service.dto.EventDto;
import com.sport.service.entities.Place;
import com.sport.service.entities.enums.common.District;
import com.sport.service.exceptions.IncompleteEventTextException;
import com.sport.service.repositories.PlaceRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Function;

class EventFromTextServiceTest {
    private static final String SOURCE =
            "Групповые занятия по скандинавской ходьбе. Парк Танаис. с 8 по 10 декабря в 11:00."
                + " Вход свободный.";
    private static final String JSON =
            """
            [{"name":"Скандинавская ходьба", "description":"Вход свободный. Занятия с нуля.",
            "address":"вход в СК Звёздный", "placeName":"Парк Танаис", "district":"SOVETSKYY",
            "date":"2026-12-08", "endDate":"2026-12-10", "time":"11:00", "link":null}]
            """;
    private final AiProviderRouter router = mock(AiProviderRouter.class);
    private final PlaceRepository places = mock(PlaceRepository.class);
    private EventFromTextService service;
    private String response = JSON;
    private String prompt;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        service =
                new EventFromTextService(
                        router,
                        new ObjectMapper(),
                        places,
                        Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC),
                        new LocationProperties("Europe/Moscow", 51.69, 39.22),
                        new ClassPathResource("prompts/ai/event_from_text.st"));
        when(router.generateStructured(anyString(), any()))
                .thenAnswer(
                        call -> {
                            prompt = call.getArgument(0);
                            Function<String, List<EventDto>> decoder = call.getArgument(1);
                            return decoder.apply(response);
                        });
    }

    @Test
    void expandsInclusiveRangeAndPreservesDetails() {
        var events = service.extract(SOURCE);
        assertThat(events)
                .extracting(EventDto::getDate)
                .containsExactly("2026-12-08", "2026-12-09", "2026-12-10");
        assertThat(events)
                .allSatisfy(
                        dto -> {
                            assertThat(dto.getTime()).isEqualTo("11:00");
                            assertThat(dto.getDescription()).contains("Вход свободный", "с нуля");
                        });
        assertThat(prompt)
                .contains(
                        "2026-12-01",
                        "Europe/Moscow",
                        "«и» и запятые обозначают перечисление отдельных дат",
                        "Контракт соответствует полям EventDto",
                        "Служебное поле EventDto.step приложение заполняет само",
                        "\"endDate\": \"2026-12-10\"",
                        SOURCE);
    }

    @Test
    void refusesOpeningHoursAndPricesWithoutCallingAi() {
        String ski =
                "Горнолыжный клуб Чертовицы | Спортивный переулок, 1А. Дневное катание 10:30-16:00,"
                        + " вечернее 18:00-22:00, Пн 18:00-22:00. Выходные 2000 рублей, будни 1500"
                        + " рублей. Дети до 6 лет бесплатно. Прокат 1000–1200 рублей.";
        assertThatThrownBy(() -> service.extract(ski)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(router, places);
    }

    @Test
    void refusesAiAnswerThatOmitsMiddleDatesOfRequestedRange() {
        response = JSON.replace("\"2026-12-10\"", "null");
        assertThatThrownBy(() -> service.extract(SOURCE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("do not match");
    }

    @ParameterizedTest
    @ValueSource(strings = {"15 декабря и 17 декабря в 11:00", "15 и 17 декабря в 11:00"})
    void conjunctionProducesOnlyListedDates(String dates) {
        String first =
                JSON.strip()
                        .substring(1, JSON.strip().length() - 1)
                        .replace("2026-12-08", "2026-12-15")
                        .replace("\"2026-12-10\"", "null");
        response = "[" + first + "," + first.replace("2026-12-15", "2026-12-17") + "]";
        assertThat(service.extract("Скандинавская ходьба. Парк Танаис. " + dates))
                .extracting(EventDto::getDate)
                .containsExactly("2026-12-15", "2026-12-17");
    }

    @Test
    void rejectsInventedMiddleDateEvenWhenAiReturnsRange() {
        response = JSON.replace("2026-12-08", "2026-12-15").replace("2026-12-10", "2026-12-17");
        assertThatThrownBy(() -> service.extract("Парк Танаис. 15 декабря и 17 декабря в 11:00"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("do not match");
    }

    @Test
    void reportsAllMissingFieldsTogetherWithoutPartialBatch() {
        String first = JSON.strip().substring(1, JSON.strip().length() - 1);
        String incomplete =
                first.replace("\"вход в СК Звёздный\"", "null")
                        .replace("\"SOVETSKYY\"", "null")
                        .replace("\"Парк Танаис\"", "null");
        response = "[" + first + "," + incomplete + "]";
        assertThatThrownBy(() -> service.extract(SOURCE))
                .isInstanceOfSatisfying(
                        IncompleteEventTextException.class,
                        error ->
                                assertThat(error.getMissingFields())
                                        .containsOnlyKeys(2)
                                        .containsEntry(
                                                2, List.of("placeName", "address", "district")));
    }

    @Test
    void fillsMissingLocationOnlyFromMatchingKnownPlaceAndAllowsUnknownTime() {
        when(places.findAll())
                .thenReturn(
                        List.of(
                                Place.builder()
                                        .name("Парк Танаис")
                                        .address("ул. Олеко Дундича, 2")
                                        .district(District.SOVETSKYY)
                                        .build()));
        response =
                JSON.replace("\"вход в СК Звёздный\"", "null")
                        .replace("\"SOVETSKYY\"", "null")
                        .replace("\"11:00\"", "null");
        assertThat(service.extract(SOURCE))
                .allSatisfy(
                        dto -> {
                            assertThat(dto.getAddress()).isEqualTo("ул. Олеко Дундича, 2");
                            assertThat(dto.getDistrict()).isEqualTo(District.SOVETSKYY);
                            assertThat(dto.getTime()).isNull();
                        });
        assertThat(prompt).contains("ул. Олеко Дундича, 2");
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", "{}", "not json", "[null]", "[{\"name\":123}]"})
    void rejectsMalformedOrIncompleteResponses(String answer) {
        response = answer;
        assertThatThrownBy(() -> service.extract(SOURCE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidDatesDistrictsLinksAndUnboundedSeries() {
        for (String invalid :
                List.of(
                        JSON.replace("2026-12-08", "2026-02-30"),
                        JSON.replace("SOVETSKYY", "ALL_DISTRICTS"),
                        JSON.replace("\"link\":null", "\"link\":\"javascript:alert(1)\""),
                        JSON.replace("2026-12-10", "2027-12-10"),
                        JSON.replace("\"name\":", "\"step\":99,\"name\":"))) {
            response = invalid;
            assertThatThrownBy(() -> service.extract(SOURCE))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
