package com.dukanKhataBackend.demo.config;

import com.dukanKhataBackend.demo.common.cache.CacheNames;

import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientPackageResponse;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientResponse;

import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;

import com.dukanKhataBackend.demo.modules.inventory.cache.InventoryCacheNames;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryItemResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventorySummaryResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryPageResponse;

import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;

import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.SimpleCacheErrorHandler;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.SerializationException;

import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;


@Configuration
@EnableCaching
public class CacheActivationConfig
        implements CachingConfigurer {


    // Existing single-value caches.

    private static final Map<String, Class<?>> SINGLE_VALUES =
            Map.of(

                    CacheNames.INGREDIENT_DETAILS,
                    IngredientResponse.class,

                    CacheNames.INGREDIENT_PACKAGE_DETAILS,
                    IngredientPackageResponse.class,

                    CacheNames.ACTIVE_RECIPES,
                    RecipeResponse.class,

                    CacheNames.RECIPE_DETAILS,
                    RecipeResponse.class
            );


    // Existing list caches.

    private static final Map<String, Class<?>> LIST_VALUES =
            Map.of(

                    CacheNames.INGREDIENTS,
                    IngredientResponse.class,

                    CacheNames.INGREDIENT_PACKAGES,
                    IngredientPackageResponse.class,

                    CacheNames.RECIPE_HISTORY,
                    RecipeResponse.class
            );


    @Bean
    RedisCacheManagerBuilderCustomizer
    transactionAwareRedisCaches(

            RedisConnectionFactory connectionFactory,

            ObjectMapper objectMapper

    ) {

        return builder -> {

            // Preserve existing transaction configuration.

            builder.transactionAware()

                    .cacheWriter(
                            RedisCacheWriter.create(
                                    connectionFactory,
                                    configurer ->
                                            configurer.immediateWrites().batchStrategy(BatchStrategies.scan(250))
                            )
                    );


            RedisCacheConfiguration defaults =
                    builder.cacheDefaults();


            // Existing single-value serialization.

            SINGLE_VALUES.forEach((name, type) ->

                    builder.withCacheConfiguration(

                            name,

                            defaults.serializeValuesWith(

                                    SerializationPair.fromSerializer(

                                            new JacksonJsonRedisSerializer<>(
                                                    objectMapper,
                                                    type
                                            )
                                    )
                            )
                    )
            );


            // Existing list serialization.

            LIST_VALUES.forEach((name, type) ->

                    builder.withCacheConfiguration(

                            name,

                            defaults.serializeValuesWith(

                                    SerializationPair.fromSerializer(

                                            new JacksonJsonRedisSerializer<>(

                                                    objectMapper,

                                                    objectMapper
                                                            .getTypeFactory()
                                                            .constructCollectionType(
                                                                    List.class,
                                                                    type
                                                            )
                                            )
                                    )
                            )
                    )
            );


            // ==========================================
            // NEW: INVENTORY ITEM CACHE
            // ==========================================

            builder.withCacheConfiguration(

                    InventoryCacheNames.INVENTORY_ITEM,

                    defaults

                            .entryTtl(
                                    InventoryCacheNames.ITEM_TTL
                            )

                            .disableCachingNullValues()

                            .serializeValuesWith(

                                    SerializationPair.fromSerializer(

                                            new JacksonJsonRedisSerializer<>(
                                                    objectMapper,
                                                    InventoryItemResponse.class
                                            )
                                    )
                            )
            );


            // ==========================================
            // NEW: INVENTORY SUMMARY CACHE
            // ==========================================

            builder.withCacheConfiguration(

                    InventoryCacheNames.INVENTORY_SUMMARY,

                    defaults

                            .entryTtl(
                                    InventoryCacheNames.SUMMARY_TTL
                            )

                            .disableCachingNullValues()

                            .serializeValuesWith(

                                    SerializationPair.fromSerializer(

                                            new JacksonJsonRedisSerializer<>(
                                                    objectMapper,
                                                    InventorySummaryResponse.class
                                            )
                                    )
                            )
            );


            // ==========================================
            // NEW: PAGINATED RESPONSE SERIALIZER
            // ==========================================

            var inventoryPageType =
                    objectMapper

                            .getTypeFactory()

                            .constructParametricType(

                                    InventoryPageResponse.class,

                                    InventoryItemResponse.class
                            );


            var pageSerializer =
                    new JacksonJsonRedisSerializer<>(

                            objectMapper,

                            inventoryPageType
                    );


            // ==========================================
            // NEW: INVENTORY LIST CACHE
            // ==========================================

            builder.withCacheConfiguration(

                    InventoryCacheNames.INVENTORY_LIST,

                    defaults

                            .entryTtl(
                                    InventoryCacheNames.LIST_TTL
                            )

                            .disableCachingNullValues()

                            .serializeValuesWith(

                                    SerializationPair.fromSerializer(
                                            pageSerializer
                                    )
                            )
            );


            // ==========================================
            // NEW: LOW-STOCK CACHE
            // ==========================================

            builder.withCacheConfiguration(

                    InventoryCacheNames.INVENTORY_LOW_STOCK,

                    defaults

                            .entryTtl(
                                    InventoryCacheNames.LOW_STOCK_TTL
                            )

                            .disableCachingNullValues()

                            .serializeValuesWith(

                                    SerializationPair.fromSerializer(
                                            pageSerializer
                                    )
                            )
            );
        };
    }


    // Preserve existing cache error handling.

    @Override
    public CacheErrorHandler errorHandler() {

        return new SimpleCacheErrorHandler() {

            @Override
            public void handleCacheGetError(

                    RuntimeException exception,

                    Cache cache,

                    Object key

            ) {

                if (exception instanceof SerializationException

                        && (
                        SINGLE_VALUES.containsKey(cache.getName())

                                || LIST_VALUES.containsKey(cache.getName())
                )) {

                    return;
                }

                super.handleCacheGetError(
                        exception,
                        cache,
                        key
                );
            }
        };
    }
}