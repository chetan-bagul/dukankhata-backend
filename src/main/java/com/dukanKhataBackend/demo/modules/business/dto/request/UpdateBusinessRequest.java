
package com.dukanKhataBackend.demo.modules.business.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateBusinessRequest(

        @NotBlank(message = "Business name is required")
        @Size(
                max = 150,
                message = "Business name must not exceed 150 characters"
        )
        String name,

        @NotBlank(message = "Business type is required")
        @Size(
                max = 100,
                message = "Business type must not exceed 100 characters"
        )
        String businessType,

        @Size(
                max = 20,
                message = "Phone number must not exceed 20 characters"
        )
        @Pattern(
                regexp = "^$|^\\+?[0-9]{10,15}$",
                message = "Enter a valid phone number"
        )
        String phone,

        @Email(message = "Enter a valid email address")
        @Size(
                max = 254,
                message = "Email must not exceed 254 characters"
        )
        String email,

        @Size(
                max = 500,
                message = "Address must not exceed 500 characters"
        )
        String address,

        @Pattern(
                regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$",
                message = "Enter a valid GST number"
        )
        String gstNumber

) {
}
