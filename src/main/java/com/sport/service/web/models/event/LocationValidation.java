package com.sport.service.web.models.event;

import java.net.URI;

final class LocationValidation {
    private LocationValidation() {}

    static boolean link(String link) {
        if (link == null || link.isBlank()) return true;
        try {
            URI uri = URI.create(link);
            return ("https".equalsIgnoreCase(uri.getScheme())
                            || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
