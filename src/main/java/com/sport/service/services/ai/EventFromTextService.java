package com.sport.service.services.ai;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sport.service.configurations.LocationProperties;
import com.sport.service.dto.EventDto;
import com.sport.service.entities.Place;
import com.sport.service.entities.enums.common.District;
import com.sport.service.exceptions.IncompleteEventTextException;
import com.sport.service.repositories.PlaceRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class EventFromTextService {
    private static final int MAX_EVENTS = 31;
    private static final Set<String> FIELDS =
            Set.of(
                    "name",
                    "description",
                    "address",
                    "placeName",
                    "district",
                    "date",
                    "endDate",
                    "time",
                    "link");
    private static final Set<String> GENERIC_PLACE_WORDS =
            Set.of(
                    "спортивный",
                    "спортивная",
                    "тренажерный",
                    "фитнес",
                    "центр",
                    "площадка",
                    "стадион",
                    "городской",
                    "воронеж",
                    "клуб");
    private static final String MONTH =
            "(?:января|февраля|марта|апреля|мая|июня|июля|августа|сентября|октября|ноября|декабря)";
    private static final Pattern DATE_IN_TEXT =
            Pattern.compile(
                    "(?iu)(?<![\\d:])(?:\\d{4}-\\d{2}-\\d{2}|(?:0?[1-9]|[12]\\d|3[01])[./](?:0?[1-9]|1[0-2])(?:[./]\\d{2,4})?|(?:0?[1-9]|[12]\\d|3[01])\\s+"
                            + MONTH
                            + ")(?!\\d)");
    private final AiProviderRouter router;
    private final ObjectMapper objectMapper;
    private final PlaceRepository places;
    private final Clock clock;
    private final LocationProperties location;
    private final String promptTemplate;

    public EventFromTextService(
            AiProviderRouter router,
            ObjectMapper objectMapper,
            PlaceRepository places,
            Clock clock,
            LocationProperties location,
            @Value("classpath:prompts/ai/event_from_text.st") Resource prompt)
            throws IOException {
        this.router = router;
        this.objectMapper = objectMapper;
        this.places = places;
        this.clock = clock;
        this.location = location;
        this.promptTemplate = prompt.getContentAsString(StandardCharsets.UTF_8);
    }

    public static boolean hasDate(String text) {
        return text != null && DATE_IN_TEXT.matcher(text).find();
    }

    public List<EventDto> extract(String text) {
        if (text == null || text.isBlank() || text.length() > 10000 || !hasDate(text)) {
            throw new IllegalArgumentException("An explicit event date is required");
        }
        Set<String> expectedDates =
                EventTextDates.parse(
                        text,
                        LocalDate.now(clock.withZone(ZoneId.of(location.timeZone()))).getYear());
        List<Place> known = matchingPlaces(text);
        try {
            var references =
                    known.stream()
                            .map(
                                    place ->
                                            Map.of(
                                                    "name",
                                                    place.getName(),
                                                    "address",
                                                    place.getAddress() == null
                                                            ? ""
                                                            : place.getAddress(),
                                                    "district",
                                                    place.getDistrict() == null
                                                            ? ""
                                                            : place.getDistrict().name()))
                            .toList();
            String prompt =
                    promptTemplate
                            .replace(
                                    "{today}",
                                    LocalDate.now(clock.withZone(ZoneId.of(location.timeZone())))
                                            .toString())
                            .replace("{timeZone}", location.timeZone())
                            .replace("{knownPlaces}", objectMapper.writeValueAsString(references))
                            .replace("{eventText}", objectMapper.writeValueAsString(text));
            ExtractionResult result =
                    router.generateStructured(
                            prompt, answer -> decode(answer, known, expectedDates));
            if (!result.missingFields().isEmpty())
                throw new IncompleteEventTextException(result.missingFields());
            return result.events();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot encode event prompt", e);
        }
    }

    private List<Place> matchingPlaces(String text) {
        String normalized = normalize(text);
        return places.findAll().stream()
                .filter(place -> place.getName() != null)
                .filter(
                        place ->
                                Arrays.stream(normalize(place.getName()).split(" "))
                                        .anyMatch(
                                                word ->
                                                        word.length() >= 5
                                                                && !GENERIC_PLACE_WORDS.contains(
                                                                        word)
                                                                && List.of(normalized.split(" "))
                                                                        .contains(word)))
                .limit(10)
                .toList();
    }

    private ExtractionResult decode(String answer, List<Place> known, Set<String> expectedDates) {
        if (answer == null || answer.length() > 100000)
            throw new IllegalArgumentException("Invalid AI event response");
        String json = answer.strip();
        if (json.startsWith("```json\n") && json.endsWith("```"))
            json = json.substring(8, json.length() - 3).strip();
        try {
            JsonNode root =
                    objectMapper
                            .reader()
                            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                            .readTree(json);
            if (root == null || !root.isArray() || root.isEmpty() || root.size() > MAX_EVENTS)
                throw new IllegalArgumentException("Invalid event list");
            Map<String, EventDto> result = new LinkedHashMap<>();
            Map<Integer, List<String>> missing = new LinkedHashMap<>();
            int eventIndex = 0;
            for (JsonNode node : root) {
                eventIndex++;
                if (!node.isObject()) throw new IllegalArgumentException("Invalid event object");
                node.fieldNames()
                        .forEachRemaining(
                                field -> {
                                    if (!FIELDS.contains(field))
                                        throw new IllegalArgumentException(
                                                "Unexpected event field");
                                });
                String name = optional(node, "name", 255);
                String description = optional(node, "description", 2200);
                String placeName = optional(node, "placeName", 255);
                String dateValue = optional(node, "date", 10);
                String address = optional(node, "address", 255);
                String districtValue = optional(node, "district", 40);
                List<Place> exactPlaces =
                        known.stream()
                                .filter(
                                        p ->
                                                placeName != null
                                                        && normalize(p.getName())
                                                                .equals(normalize(placeName)))
                                .toList();
                if (exactPlaces.size() == 1) {
                    Place match = exactPlaces.getFirst();
                    if (address == null) address = match.getAddress();
                    if (districtValue == null && match.getDistrict() != null)
                        districtValue = match.getDistrict().name();
                }
                List<String> fields = new ArrayList<>();
                if (name == null) fields.add("name");
                if (description == null) fields.add("description");
                if (placeName == null) fields.add("placeName");
                if (address == null || address.isBlank()) fields.add("address");
                if (districtValue == null || districtValue.equals(District.ALL_DISTRICTS.name()))
                    fields.add("district");
                if (dateValue == null) fields.add("date");
                if (!fields.isEmpty()) {
                    missing.put(eventIndex, fields);
                    continue;
                }
                if (address.length() > 255)
                    throw new IllegalArgumentException("Event address is too long");
                District district = District.valueOf(districtValue);
                LocalDate date = LocalDate.parse(dateValue);
                String endValue = optional(node, "endDate", 10);
                LocalDate end = endValue == null ? date : LocalDate.parse(endValue);
                long days = ChronoUnit.DAYS.between(date, end);
                if (days < 0 || days >= MAX_EVENTS)
                    throw new IllegalArgumentException("Invalid event date range");
                String timeValue = optional(node, "time", 8);
                String time = timeValue == null ? null : LocalTime.parse(timeValue).toString();
                String link = optional(node, "link", 1500);
                if (link != null) {
                    var uri = URI.create(link);
                    if (!("https".equalsIgnoreCase(uri.getScheme())
                                    || "http".equalsIgnoreCase(uri.getScheme()))
                            || uri.getHost() == null)
                        throw new IllegalArgumentException("Invalid event link");
                }
                if (HtmlUtils.htmlEscape(
                                        name
                                                + description
                                                + address
                                                + placeName
                                                + (link == null ? "" : link))
                                .length()
                        > 3400)
                    throw new IllegalArgumentException("Event notification is too long");
                for (LocalDate day = date; !day.isAfter(end); day = day.plusDays(1)) {
                    EventDto dto =
                            new EventDto(
                                    name,
                                    address,
                                    description,
                                    link,
                                    placeName,
                                    day.toString(),
                                    time,
                                    district,
                                    0);
                    result.putIfAbsent(
                            normalize(name) + "|" + day + "|" + time + "|" + normalize(placeName),
                            dto);
                    if (result.size() > MAX_EVENTS)
                        throw new IllegalArgumentException("Too many events");
                }
            }
            if (!missing.isEmpty()) return new ExtractionResult(List.of(), missing);
            Set<String> actualDates = new HashSet<>();
            result.values().forEach(dto -> actualDates.add(dto.getDate()));
            if (!actualDates.equals(expectedDates)) {
                throw new IllegalArgumentException(
                        "AI dates do not match the explicit source dates");
            }
            return new ExtractionResult(new ArrayList<>(result.values()), Map.of());
        } catch (IOException | DateTimeException e) {
            throw new IllegalArgumentException("Invalid event JSON or date/time", e);
        }
    }

    private record ExtractionResult(
            List<EventDto> events, Map<Integer, List<String>> missingFields) {}

    private String optional(JsonNode node, String field, int maxLength) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) return null;
        if (!value.isTextual())
            throw new IllegalArgumentException("Expected text in event field: " + field);
        String text = value.textValue().strip();
        if (text.length() > maxLength)
            throw new IllegalArgumentException("Event field is too long: " + field);
        return text.isEmpty() ? null : text;
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT)
                .replace('ё', 'е')
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .strip();
    }
}
