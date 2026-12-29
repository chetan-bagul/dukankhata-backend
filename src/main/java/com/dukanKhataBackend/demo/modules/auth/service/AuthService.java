
package com.dukanKhataBackend.demo.modules.auth.service;

import com.dukanKhataBackend.demo.modules.auth.dto.request.RegisterRequest;
import com.dukanKhataBackend.demo.modules.user.dto.response.UserResponse;

public interface AuthService {

    UserResponse register(RegisterRequest registerRequest);
}
