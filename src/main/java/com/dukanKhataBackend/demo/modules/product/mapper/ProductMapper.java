package com.dukanKhataBackend.demo.modules.product.mapper;

import com.dukanKhataBackend.demo.modules.product.dto.request.CreateProductRequest;
import com.dukanKhataBackend.demo.modules.product.dto.request.UpdateProductRequest;
import com.dukanKhataBackend.demo.modules.product.dto.response.ProductResponse;
import com.dukanKhataBackend.demo.modules.product.entity.Product;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component
public class ProductMapper {

    // Convert create request into Product entity
    public Product toEntity(CreateProductRequest request, Long businessId) {

        return Product.builder()
                .businessId(businessId)
                .name(request.name().strip())
                .trackingType(request.trackingType())
                .sellingUnit(request.sellingUnit().strip())
                .sellingPrice(normalizePrice(request.sellingPrice()))
                .active(true)
                .build();
    }

    // Update an existing Product entity
    public void updateEntity(Product product, UpdateProductRequest request) {

        product.setName(request.name().strip());

        product.setSellingUnit(request.sellingUnit().strip());

        product.setSellingPrice(normalizePrice(request.sellingPrice()));
    }

    // Convert Product entity into response DTO
    public ProductResponse toResponse(Product product) {

        return ProductResponse.builder()
                .id(product.getId())
                .businessId(product.getBusinessId())
                .name(product.getName())
                .trackingType(product.getTrackingType())
                .sellingUnit(product.getSellingUnit())
                .sellingPrice(product.getSellingPrice())
                .inventoryPolicy(product.getInventoryPolicy())
                .estimatedUnitCost(product.getEstimatedUnitCost())
                .cupIngredients(new java.util.LinkedHashMap<>(product.getCupIngredients()))
                .active(product.isActive())
                .createdAt(product.getCreatedAt())
                .updatedAt(product.getUpdatedAt())
                .build();
    }

    // Maintain two decimal places without silent rounding
    private BigDecimal normalizePrice(BigDecimal price) {

        return price.setScale(2, RoundingMode.UNNECESSARY);
    }
}
