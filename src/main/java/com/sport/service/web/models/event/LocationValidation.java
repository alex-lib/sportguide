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

    static boolean coordinates(String coordinates) {
        if (coordinates == null || coordinates.isBlank()) return true;
        try {
            String[] parts = coordinates.split(",", -1);
            if (parts.length != 2) return false;
            double lat = Double.parseDouble(parts[0].strip());
            double lon = Double.parseDouble(parts[1].strip());
            return Double.isFinite(lat)
                    && Double.isFinite(lon)
                    && Math.abs(lat) <= 90
                    && Math.abs(lon) <= 180;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
