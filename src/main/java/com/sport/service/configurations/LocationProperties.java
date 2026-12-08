package com.sport.service.configurations;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.location")
public record LocationProperties(String timeZone, double latitude, double longitude) {}
