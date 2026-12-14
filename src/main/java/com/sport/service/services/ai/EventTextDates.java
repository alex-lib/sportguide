package com.sport.service.services.ai;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Dates explicitly present in an event text; conjunctions never expand a range. */
final class EventTextDates {
    private static final List<String> MONTHS =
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
    private static final String MONTH = "(?:" + String.join("|", MONTHS) + ")";
    private static final String DAY = "(?:0?[1-9]|[12]\\d|3[01])";
    private static final String NUMERIC =
            "(?:\\d{4}-\\d{2}-\\d{2}|" + DAY + "[./](?:0?[1-9]|1[0-2])(?:[./](?:\\d{4}|\\d{2}))?)";
    private static final Pattern RUSSIAN_RANGE =
            Pattern.compile(
                    "(?iu)(?<![\\d:])("
                            + DAY
                            + ")(?:\\s+("
                            + MONTH
                            + ")(?:\\s+(\\d{4}))?)?\\s*(?:[-–—]|по)\\s*("
                            + DAY
                            + ")\\s+("
                            + MONTH
                            + ")(?:\\s+(\\d{4}))?(?!\\d)");
    private static final Pattern NUMERIC_RANGE =
            Pattern.compile(
                    "(?iu)(?<![\\d:])("
                            + NUMERIC
                            + ")\\s*(?:[-–—]|по)\\s*("
                            + NUMERIC
                            + ")(?!\\d)");
    private static final Pattern RUSSIAN_LIST =
            Pattern.compile(
                    "(?iu)(?<![\\d:])("
                            + DAY
                            + "(?:\\s*(?:,\\s*(?:и\\s+)?|и\\s+)"
                            + DAY
                            + ")*)\\s+("
                            + MONTH
                            + ")(?:\\s+(\\d{4}))?(?!\\d)");
    private static final Pattern NUMERIC_DATE =
            Pattern.compile("(?<![\\d:])" + NUMERIC + "(?!\\d)");

    private EventTextDates() {}

    static Set<String> parse(String text, int currentYear) {
        Set<String> dates = new LinkedHashSet<>();
        StringBuilder remaining = new StringBuilder(text);
        try {
            Matcher range = RUSSIAN_RANGE.matcher(text);
            while (range.find()) {
                int endYear = year(range.group(6), currentYear);
                int startYear = year(range.group(3), endYear);
                int endMonth = month(range.group(5));
                int startMonth = range.group(2) == null ? endMonth : month(range.group(2));
                addRange(
                        dates,
                        LocalDate.of(startYear, startMonth, Integer.parseInt(range.group(1))),
                        LocalDate.of(endYear, endMonth, Integer.parseInt(range.group(4))));
                erase(remaining, range.start(), range.end());
            }
            range = NUMERIC_RANGE.matcher(remaining.toString());
            while (range.find()) {
                addRange(
                        dates,
                        numeric(range.group(1), currentYear),
                        numeric(range.group(2), currentYear));
                erase(remaining, range.start(), range.end());
            }
            Matcher list = RUSSIAN_LIST.matcher(remaining.toString());
            while (list.find()) {
                int year = year(list.group(3), currentYear);
                int month = month(list.group(2));
                for (String day : list.group(1).split("\\D+")) {
                    dates.add(LocalDate.of(year, month, Integer.parseInt(day)).toString());
                }
                erase(remaining, list.start(), list.end());
            }
            Matcher numeric = NUMERIC_DATE.matcher(remaining.toString());
            while (numeric.find()) dates.add(numeric(numeric.group(), currentYear).toString());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Invalid source date", e);
        }
        if (dates.isEmpty() || dates.size() > 31)
            throw new IllegalArgumentException("Invalid number of source dates");
        return Set.copyOf(dates);
    }

    private static void addRange(Set<String> dates, LocalDate start, LocalDate end) {
        long days = ChronoUnit.DAYS.between(start, end);
        if (days < 0 || days >= 31) throw new IllegalArgumentException("Invalid source date range");
        start.datesUntil(end.plusDays(1)).forEach(day -> dates.add(day.toString()));
    }

    private static LocalDate numeric(String text, int currentYear) {
        if (text.indexOf('-') >= 0) return LocalDate.parse(text);
        String[] parts = text.split("[./]");
        int year = parts.length == 2 ? currentYear : Integer.parseInt(parts[2]);
        if (parts.length == 3 && parts[2].length() == 2) year += 2000;
        return LocalDate.of(year, Integer.parseInt(parts[1]), Integer.parseInt(parts[0]));
    }

    private static int month(String month) {
        return MONTHS.indexOf(month.toLowerCase(Locale.ROOT)) + 1;
    }

    private static int year(String year, int fallback) {
        return year == null ? fallback : Integer.parseInt(year);
    }

    private static void erase(StringBuilder text, int start, int end) {
        for (int i = start; i < end; i++) text.setCharAt(i, ' ');
    }
}
