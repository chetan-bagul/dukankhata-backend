
package com.dukanKhataBackend.demo.modules.auth.dto.response;

import lombok.Builder;
import lombok.Getter;

import com.dukanKhataBackend.demo.modules.user.dto.response.UserResponse;

@Getter
@Builder
public class LoginResponse {

    private UserResponse user;

    private int sessionTimeout;
}
