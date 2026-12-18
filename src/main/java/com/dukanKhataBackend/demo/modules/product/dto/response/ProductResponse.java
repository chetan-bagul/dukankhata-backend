
package com.dukanKhataBackend.demo.modules.product.dto.response;

import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;

import lombok.Builder;

import java.math.BigDecimal;
import java.io.Serializable;
import java.time.Instant;

@Builder
public record ProductResponse(

        Long id,

        Long businessId,

        String name,

        ProductTrackingType trackingType,

        String sellingUnit,

        BigDecimal sellingPrice,

        boolean active,

        Instant createdAt,

        Instant updatedAt

) implements Serializable {
    private static final long serialVersionUID = 1L;
}
