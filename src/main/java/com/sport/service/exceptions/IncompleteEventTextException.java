package com.sport.service.exceptions;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class IncompleteEventTextException extends IllegalArgumentException {
    private final Map<Integer, List<String>> missingFields;

    public IncompleteEventTextException(Map<Integer, List<String>> missingFields) {
        super("Required event fields are missing");
        Map<Integer, List<String>> copy = new LinkedHashMap<>();
        missingFields.forEach((index, fields) -> copy.put(index, List.copyOf(fields)));
        this.missingFields = Collections.unmodifiableMap(copy);
    }

    public Map<Integer, List<String>> getMissingFields() {
        return missingFields;
    }
}
