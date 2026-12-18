
package com.dukanKhataBackend.demo.modules.business.mapper;

import com.dukanKhataBackend.demo.modules.business.dto.request.CreateBusinessRequest;
import com.dukanKhataBackend.demo.modules.business.dto.request.UpdateBusinessRequest;
import com.dukanKhataBackend.demo.modules.business.dto.response.BusinessResponse;
import com.dukanKhataBackend.demo.modules.business.entity.Business;

import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class BusinessMapper {

    public Business toEntity(
            CreateBusinessRequest request,
            Long ownerId
    ) {

        return Business.builder()
                .ownerId(ownerId)
                .name(request.name().strip())
                .businessType(request.businessType().strip())
                .phone(normalizeOptional(request.phone()))
                .email(normalizeEmail(request.email()))
                .address(normalizeOptional(request.address()))
                .gstNumber(normalizeOptional(request.gstNumber()))
                .active(true)
                .build();
    }

    public void updateEntity(
            Business business,
            UpdateBusinessRequest request
    ) {

        business.setName(request.name().strip());

        business.setBusinessType(
                request.businessType().strip()
        );

        business.setPhone(
                normalizeOptional(request.phone())
        );

        business.setEmail(
                normalizeEmail(request.email())
        );

        business.setAddress(
                normalizeOptional(request.address())
        );

        business.setGstNumber(
                normalizeOptional(request.gstNumber())
        );
    }

    public BusinessResponse toResponse(Business business) {

        return BusinessResponse.builder()
                .id(business.getId())
                .name(business.getName())
                .businessType(business.getBusinessType())
                .phone(business.getPhone())
                .email(business.getEmail())
                .address(business.getAddress())
                .gstNumber(business.getGstNumber())
                .active(business.isActive())
                .createdAt(business.getCreatedAt())
                .updatedAt(business.getUpdatedAt())
                .build();
    }

    private String normalizeOptional(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.strip();
    }

    private String normalizeEmail(String email) {

        String normalizedEmail = normalizeOptional(email);

        if (normalizedEmail == null) {
            return null;
        }

        return normalizedEmail.toLowerCase(Locale.ROOT);
    }
}
