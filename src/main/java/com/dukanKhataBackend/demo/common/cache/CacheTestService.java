
package com.dukanKhataBackend.demo.common.cache;

import lombok.extern.slf4j.Slf4j;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class CacheTestService {

    @Cacheable(
            value = CacheNames.TEST,
            key = "#p0"
    )
    public String getData(Long id) {

        log.info("Executing original method for ID: {}", id);

        return "Dummy cache data for ID: " + id;
    }

    @CacheEvict(
            value = CacheNames.TEST,
            key = "#p0"
    )
    public void removeData(Long id) {

        log.info("Removing cached data for ID: {}", id);
    }
}
