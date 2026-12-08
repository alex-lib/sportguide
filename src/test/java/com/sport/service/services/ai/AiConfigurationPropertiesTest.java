package com.sport.service.services.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sport.service.configurations.LocationProperties;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;

class AiConfigurationPropertiesTest {
    @Test
    void applicationYamlLoadsWithoutDuplicateKeysAndKeepsExistingAppSettings() throws Exception {
        var source =
                new YamlPropertySourceLoader()
                        .load("application", new ClassPathResource("application.yml"))
                        .getFirst();
        assertEquals("openai/gpt-oss-120b", source.getProperty("app.ai.primary.model"));
        assertEquals("openrouter/free", source.getProperty("app.ai.fallback.model"));
        assertEquals(true, source.getProperty("app.redis.enable"));
        var location =
                new Binder(ConfigurationPropertySources.from(source))
                        .bind("app.location", LocationProperties.class)
                        .get();
        assertEquals("Europe/Moscow", location.timeZone());
        assertEquals(51.694235, location.latitude());
        assertEquals(39.227656, location.longitude());
    }
}
