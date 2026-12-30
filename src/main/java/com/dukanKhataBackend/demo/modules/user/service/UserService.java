
package com.dukanKhataBackend.demo.modules.user.service;

import com.dukanKhataBackend.demo.modules.user.dto.request.UpdateUserRequest;
import com.dukanKhataBackend.demo.modules.user.dto.response.UserResponse;

public interface UserService {

    UserResponse getCurrentUser();

    UserResponse updateCurrentUser(
            UpdateUserRequest request
    );
}
