package com.sport.service.configurations;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.sport.service.constants.Constants;
import com.sport.service.store.notifications.NotificationListener;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration
public class RedisConfiguration {

    @Bean(name = "botCommandSessionRedisTemplate")
    @Primary
    public RedisTemplate<String, Object> botCommandSessionRedisTemplate(RedisConnectionFactory connectionFactory) {
        return createRedisTemplate(connectionFactory);
    }

    @Bean(name = "notificationRedisTemplate")
    public RedisTemplate<String, Object> notificationRedisTemplate(RedisConnectionFactory connectionFactory) {
        return createRedisTemplate(connectionFactory);
    }

    private RedisTemplate<String, Object> createRedisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        StringRedisSerializer keySerializer = new StringRedisSerializer();
        ObjectMapper mapper = new ObjectMapper();
        mapper.activateDefaultTyping(
                BasicPolymorphicTypeValidator.builder()
                        .allowIfSubType("com.sport.service.")
                        .allowIfSubType("java.util.")
                        .allowIfSubType("java.time.")
                        .build(),
                ObjectMapper.DefaultTyping.NON_FINAL);
        Jackson2JsonRedisSerializer<Object> valueSerializer = new Jackson2JsonRedisSerializer<>(mapper, Object.class);
        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);
        template.afterPropertiesSet();
        return template;
    }

    @Bean
    public RedisMessageListenerContainer container(RedisConnectionFactory connectionFactory, NotificationListener listener) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(listener, weatherTopic());
        container.addMessageListener(listener, eventTopic());
        container.addMessageListener(listener, placeTopic());
        container.addMessageListener(listener, coachTopic());
        container.addMessageListener(listener, jointTrainingTopic());
        container.addMessageListener(listener, subscriberToAdminTopic());
        container.addMessageListener(listener, adminToSubscriberTopic());
        container.addMessageListener(listener, adminAlertTopic());
        return container;
    }

    @Bean
    public ChannelTopic weatherTopic() {
        return new ChannelTopic(Constants.WEATHER_CHANNEL_NAME);
    }

    @Bean
    public ChannelTopic eventTopic() {
        return new ChannelTopic(Constants.EVENT_CHANNEL_NAME);
    }

    @Bean
    public ChannelTopic placeTopic() {
        return new ChannelTopic(Constants.PLACE_CHANNEL_NAME);
    }

    @Bean
    public ChannelTopic coachTopic() {
        return new ChannelTopic(Constants.COACH_CHANNEL_NAME);
    }

    @Bean
    public ChannelTopic jointTrainingTopic() {
        return new ChannelTopic(Constants.JOINT_TRAINING_CHANNEL_NAME);
    }

    @Bean
    public ChannelTopic subscriberToAdminTopic() {
        return new ChannelTopic(Constants.SUBSCRIBER_TO_ADMIN_CHANNEL_NAME);
    }

    @Bean
    public ChannelTopic adminToSubscriberTopic() {
        return new ChannelTopic(Constants.ADMIN_TO_SUBSCRIBER_CHANNEL_NAME);
    }

    @Bean
    public ChannelTopic adminAlertTopic() {
        return new ChannelTopic(Constants.ADMIN_ALERT_CHANNEL_NAME);
    }
}
