package com.dukanKhataBackend.demo.modules.product.service;

import com.dukanKhataBackend.demo.modules.product.dto.request.CreateProductRequest;
import com.dukanKhataBackend.demo.modules.product.dto.request.UpdateProductRequest;
import com.dukanKhataBackend.demo.modules.product.dto.response.ProductResponse;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;

import java.util.List;

public interface ProductService {

    ProductResponse createProduct(
            Long businessId,
            CreateProductRequest request
    );

    List<ProductResponse> getAllProducts(
            Long businessId,
            ProductTrackingType trackingType,
            Boolean active
    );

    ProductResponse getProductById(
            Long businessId,
            Long productId
    );

    ProductResponse updateProduct(
            Long businessId,
            Long productId,
            UpdateProductRequest request
    );

    ProductResponse archiveProduct(
            Long businessId,
            Long productId
    );

    ProductResponse restoreProduct(
            Long businessId,
            Long productId
    );

}
