package com.sport.service.services.ai;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sport.service.configurations.LocationProperties;
import com.sport.service.dto.EventDto;
import com.sport.service.entities.Place;
import com.sport.service.entities.enums.common.District;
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
    private static final List<String> MONTH_NAMES =
            List.of(
                    "января",
                    "февраля",
                    "марта",
                    "апреля",
                    "мая",
                    "июня",
                    "июля",
                    "августа",
                    "сентября",
                    "октября",
                    "ноября",
                    "декабря");
    private static final Pattern DATE_RANGE_IN_TEXT =
            Pattern.compile(
                    "(?iu)(?<![\\d:])(\\d{1,2})\\s*(?:и|[-–—]|по)\\s*(\\d{1,2})\\s+("
                            + MONTH
                            + ")(?:\\s+(\\d{4}))?");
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
        Set<String> expectedRangeDates = rangeDates(text);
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
            return router.generateStructured(
                    prompt, answer -> decode(answer, known, expectedRangeDates));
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

    private List<EventDto> decode(
            String answer, List<Place> known, Set<String> expectedRangeDates) {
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
            for (JsonNode node : root) {
                if (!node.isObject()) throw new IllegalArgumentException("Invalid event object");
                node.fieldNames()
                        .forEachRemaining(
                                field -> {
                                    if (!FIELDS.contains(field))
                                        throw new IllegalArgumentException(
                                                "Unexpected event field");
                                });
                String name = required(node, "name", 255);
                String description = required(node, "description", 2200);
                String placeName = required(node, "placeName", 255);
                String address = optional(node, "address", 255);
                String districtValue = optional(node, "district", 40);
                List<Place> exactPlaces =
                        known.stream()
                                .filter(p -> normalize(p.getName()).equals(normalize(placeName)))
                                .toList();
                if (exactPlaces.size() == 1) {
                    Place match = exactPlaces.getFirst();
                    if (address == null) address = match.getAddress();
                    if (districtValue == null && match.getDistrict() != null)
                        districtValue = match.getDistrict().name();
                }
                if (address == null
                        || address.isBlank()
                        || address.length() > 255
                        || districtValue == null)
                    throw new IllegalArgumentException("Missing address or district");
                District district = District.valueOf(districtValue);
                if (district == District.ALL_DISTRICTS)
                    throw new IllegalArgumentException("A specific district is required");
                LocalDate date = LocalDate.parse(required(node, "date", 10));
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
            Set<String> actualDates = new HashSet<>();
            result.values().forEach(dto -> actualDates.add(dto.getDate()));
            if (!actualDates.containsAll(expectedRangeDates)) {
                throw new IllegalArgumentException(
                        "AI omitted dates from the requested inclusive range");
            }
            return new ArrayList<>(result.values());
        } catch (IOException | DateTimeException e) {
            throw new IllegalArgumentException("Invalid event JSON or date/time", e);
        }
    }

    private Set<String> rangeDates(String text) {
        Set<String> dates = new HashSet<>();
        var match = DATE_RANGE_IN_TEXT.matcher(text);
        while (match.find()) {
            int month = MONTH_NAMES.indexOf(match.group(3).toLowerCase(Locale.ROOT)) + 1;
            int year =
                    match.group(4) == null
                            ? LocalDate.now(clock.withZone(ZoneId.of(location.timeZone())))
                                    .getYear()
                            : Integer.parseInt(match.group(4));
            try {
                LocalDate start = LocalDate.of(year, month, Integer.parseInt(match.group(1)));
                LocalDate end = LocalDate.of(year, month, Integer.parseInt(match.group(2)));
                if (end.isBefore(start))
                    throw new IllegalArgumentException("Invalid source date range");
                start.datesUntil(end.plusDays(1)).forEach(day -> dates.add(day.toString()));
                if (dates.size() > MAX_EVENTS)
                    throw new IllegalArgumentException("Too many event dates");
            } catch (DateTimeException e) {
                throw new IllegalArgumentException("Invalid source date range", e);
            }
        }
        return dates;
    }

    private String required(JsonNode node, String field, int maxLength) {
        String value = optional(node, field, maxLength);
        if (value == null) throw new IllegalArgumentException("Missing event field: " + field);
        return value;
    }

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
