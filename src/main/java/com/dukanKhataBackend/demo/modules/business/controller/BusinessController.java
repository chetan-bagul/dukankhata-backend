
package com.dukanKhataBackend.demo.modules.business.controller;

import com.dukanKhataBackend.demo.common.response.ApiResponse;

import com.dukanKhataBackend.demo.modules.business.dto.request.CreateBusinessRequest;
import com.dukanKhataBackend.demo.modules.business.dto.request.UpdateBusinessRequest;
import com.dukanKhataBackend.demo.modules.business.dto.response.BusinessResponse;
import com.dukanKhataBackend.demo.modules.business.service.BusinessService;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/businesses")
@RequiredArgsConstructor
public class BusinessController {

    private final BusinessService businessService;


    // 1. Create a new business
    @PostMapping
    public ResponseEntity<ApiResponse<BusinessResponse>> createBusiness(
            @Valid @RequestBody CreateBusinessRequest request
    ) {

        BusinessResponse response =
                businessService.createBusiness(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Business created successfully",
                        response
                ));
    }


    // 2. Get all businesses of the current owner
    @GetMapping
    public ResponseEntity<ApiResponse<List<BusinessResponse>>> getAllBusinesses() {

        List<BusinessResponse> response =
                businessService.getAllBusinesses();

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Businesses retrieved successfully",
                        response
                )
        );
    }


    // 3. Get a specific business
    @GetMapping("/{businessId}")
    public ResponseEntity<ApiResponse<BusinessResponse>> getBusinessById(
            @PathVariable("businessId") Long businessId
    ) {

        BusinessResponse response =
                businessService.getBusinessById(businessId);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Business retrieved successfully",
                        response
                )
        );
    }


    // 4. Update an existing business
    @PutMapping("/{businessId}")
    public ResponseEntity<ApiResponse<BusinessResponse>> updateBusiness(
            @PathVariable("businessId") Long businessId,
            @Valid @RequestBody UpdateBusinessRequest request
    ) {

        BusinessResponse response =
                businessService.updateBusiness(
                        businessId,
                        request
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Business updated successfully",
                        response
                )
        );
    }
}
