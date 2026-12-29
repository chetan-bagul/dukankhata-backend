
package com.dukanKhataBackend.demo.modules.business.service;

import com.dukanKhataBackend.demo.modules.business.dto.request.CreateBusinessRequest;
import com.dukanKhataBackend.demo.modules.business.dto.request.UpdateBusinessRequest;
import com.dukanKhataBackend.demo.modules.business.dto.response.BusinessResponse;
import com.dukanKhataBackend.demo.modules.business.entity.Business;

import java.util.List;

public interface BusinessService {

    BusinessResponse createBusiness(
            CreateBusinessRequest request
    );

    List<BusinessResponse> getAllBusinesses();

    BusinessResponse getBusinessById(
            Long businessId
    );

    BusinessResponse updateBusiness(
            Long businessId,
            UpdateBusinessRequest request
    );

    Business requireOwnedBusiness(
            Long businessId
    );
}
