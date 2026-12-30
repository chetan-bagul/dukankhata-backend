
package com.dukanKhataBackend.demo.modules.business.dto.response;

import lombok.Builder;

import java.io.Serializable;
import java.time.Instant;

@Builder
public record BusinessResponse(

        Long id,

        String name,

        String businessType,

        String phone,

        String email,

        String address,

        String gstNumber,

        boolean active,

        Instant createdAt,

        Instant updatedAt

) implements Serializable {
    private static final long serialVersionUID = 1L;
}
