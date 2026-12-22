package com.eaio.platform.infrastructure.cache;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration(proxyBeanMethods = false)
class CacheInvalidationBroadcastConfig {

    @Bean
    RedisMessageListenerContainer cacheInvalidationContainer(Environment environment,
            RedisConnectionFactory connectionFactory, CacheInvalidationSubscriber subscriber,
            CacheInvalidationPublisher publisher) {
        if (!RedisPresence.isConfigured(environment)) {
            return null;
        }
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(subscriber, new ChannelTopic(publisher.channel()));
        return container;
    }
}
