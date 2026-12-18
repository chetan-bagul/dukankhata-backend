
package com.dukanKhataBackend.demo.modules.user.controller;

import com.dukanKhataBackend.demo.common.response.ApiResponse;
import com.dukanKhataBackend.demo.modules.user.dto.request.UpdateUserRequest;
import com.dukanKhataBackend.demo.modules.user.dto.response.UserResponse;
import com.dukanKhataBackend.demo.modules.user.service.UserService;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>>
    getCurrentUser() {

        UserResponse response =
                userService.getCurrentUser();

        return ResponseEntity.ok(
                ApiResponse.success(
                        "User retrieved successfully",
                        response
                )
        );
    }

    @PutMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>>
    updateCurrentUser(
            @Valid @RequestBody UpdateUserRequest request
    ) {

        UserResponse response =
                userService.updateCurrentUser(request);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "User profile updated successfully",
                        response
                )
        );
    }
}
