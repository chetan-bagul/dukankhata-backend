package com.dukanKhataBackend.demo.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.CommandLineRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
@org.springframework.context.annotation.Profile("redis-test")
@RequiredArgsConstructor
public class RedisConnectionTest implements CommandLineRunner {

    private final StringRedisTemplate redisTemplate;

    @Override
    public void run(String... args) {

        String key = "dukankhata:test:connection";

        redisTemplate.opsForValue().set(key, "Redis connected successfully", Duration.ofMinutes(1));

        String value = redisTemplate.opsForValue().get(key);

        log.info("Redis test result: {}", value);

        redisTemplate.delete(key);
    }
}
