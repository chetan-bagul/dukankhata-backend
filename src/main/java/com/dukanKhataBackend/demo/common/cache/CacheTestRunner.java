

package com.dukanKhataBackend.demo.common.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

@Slf4j
@Component
@Profile("cache-test")
@RequiredArgsConstructor
public class CacheTestRunner implements CommandLineRunner {

    private final CacheTestService cacheTestService;

    @Override
    public void run(String... args) {

        Long id = 1L;

        // Remove any previous test data
        cacheTestService.removeData(id);

        try {

            log.info("First request - Cache Miss");

            String firstResult =
                    cacheTestService.getData(id);

            log.info("First result: {}", firstResult);

            log.info("Second request - Expected Cache Hit");

            String secondResult =
                    cacheTestService.getData(id);

            log.info("Second result: {}", secondResult);

        } finally {

            // Clean up temporary test data
            cacheTestService.removeData(id);
        }
    }
}
