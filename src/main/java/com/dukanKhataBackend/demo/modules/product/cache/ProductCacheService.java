package com.dukanKhataBackend.demo.modules.product.cache;

import com.dukanKhataBackend.demo.config.CacheNames;

import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.product.dto.response.ProductResponse;
import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.product.mapper.ProductMapper;
import com.dukanKhataBackend.demo.modules.product.repository.ProductRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;

import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductCacheService {

    private final ProductRepository productRepository;

    private final ProductMapper productMapper;

    // Retrieve and cache the complete product list
    @Cacheable(
            value = CacheNames.PRODUCTS,
            key = "'business:' + #p0"
    )
    public List<ProductResponse> getProducts(
            Long businessId
    ) {

        log.debug(
                "Product list cache miss. Business ID: {}",
                businessId
        );

        return productRepository
                .findAllByBusinessIdOrderByNameAsc(businessId)
                .stream()
                .map(productMapper::toResponse)
                .toList();

    }

    // Retrieve and cache individual product details
    @Cacheable(
            value = CacheNames.PRODUCT_DETAILS,
            key = "'business:' + #p0 + ':product:' + #p1"
    )
    public ProductResponse getProductDetails(
            Long businessId,
            Long productId
    ) {

        log.debug(
                "Product details cache miss. Business ID: {}, Product ID: {}",
                businessId,
                productId
        );

        Product product = productRepository
                .findByIdAndBusinessId(
                        productId,
                        businessId
                )
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Product not found"
                        )
                );

        return productMapper.toResponse(product);

    }

    // Evict the product list after creation
    @CacheEvict(
            value = CacheNames.PRODUCTS,
            key = "'business:' + #p0"
    )
    public void evictProductList(
            Long businessId
    ) {

        log.debug(
                "Product list eviction requested. Business ID: {}",
                businessId
        );

    }

    // Evict list and details after product modification
    @Caching(
            evict = {

                    @CacheEvict(
                            value = CacheNames.PRODUCTS,
                            key = "'business:' + #p0"
                    ),

                    @CacheEvict(
                            value = CacheNames.PRODUCT_DETAILS,
                            key = "'business:' + #p0 + ':product:' + #p1"
                    )

            }
    )
    public void evictProductCaches(
            Long businessId,
            Long productId
    ) {

        log.debug(
                "Product cache eviction requested. Business ID: {}, Product ID: {}",
                businessId,
                productId
        );

    }

}
