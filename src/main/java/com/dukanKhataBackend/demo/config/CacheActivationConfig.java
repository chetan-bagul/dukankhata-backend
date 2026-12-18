package com.dukanKhataBackend.demo.config;

import com.dukanKhataBackend.demo.common.cache.CacheNames;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientPackageResponse;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientResponse;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.SimpleCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.SerializationException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;


/**
 * Enables annotation-based caching throughout
 * the Dukaan Khata Spring Boot application.
 *
 * Spring Boot supplies Redis cache defaults from application.yaml.
 */
@Configuration
@EnableCaching
public class CacheActivationConfig implements CachingConfigurer {
    private static final Map<String, Class<?>> SINGLE_VALUES = Map.of(
            CacheNames.INGREDIENT_DETAILS, IngredientResponse.class,
            CacheNames.INGREDIENT_PACKAGE_DETAILS, IngredientPackageResponse.class,
            CacheNames.ACTIVE_RECIPES, RecipeResponse.class,
            CacheNames.RECIPE_DETAILS, RecipeResponse.class);

    private static final Map<String, Class<?>> LIST_VALUES = Map.of(
            CacheNames.INGREDIENTS, IngredientResponse.class,
            CacheNames.INGREDIENT_PACKAGES, IngredientPackageResponse.class,
            CacheNames.RECIPE_HISTORY, RecipeResponse.class);

    @Bean
    RedisCacheManagerBuilderCustomizer transactionAwareRedisCaches(RedisConnectionFactory connectionFactory,
                                                                    ObjectMapper objectMapper) {
        return builder -> {
            builder.transactionAware()
                    .cacheWriter(RedisCacheWriter.create(connectionFactory, configurer -> configurer.immediateWrites()));
            RedisCacheConfiguration defaults = builder.cacheDefaults();
            SINGLE_VALUES.forEach((name, type) -> builder.withCacheConfiguration(name,
                    defaults.serializeValuesWith(SerializationPair.fromSerializer(
                            new JacksonJsonRedisSerializer<>(objectMapper, type)))));
            LIST_VALUES.forEach((name, type) -> builder.withCacheConfiguration(name,
                    defaults.serializeValuesWith(SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(
                            objectMapper, objectMapper.getTypeFactory().constructCollectionType(List.class, type))))));
        };
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new SimpleCacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
                // A legacy encoded value becomes a miss and the normal loader replaces it.
                if (exception instanceof SerializationException
                        && (SINGLE_VALUES.containsKey(cache.getName()) || LIST_VALUES.containsKey(cache.getName()))) {
                    return;
                }
                super.handleCacheGetError(exception, cache, key);
            }
        };
    }
}

