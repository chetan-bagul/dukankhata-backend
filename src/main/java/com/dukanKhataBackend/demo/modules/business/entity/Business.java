
package com.dukanKhataBackend.demo.modules.business.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "businesses",
        schema = "dukan_khata"
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Business {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(
            name = "owner_id",
            nullable = false,
            updatable = false
    )
    @Setter(AccessLevel.NONE)
    private Long ownerId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(
            name = "business_type",
            nullable = false,
            length = 100
    )
    private String businessType;

    @Column(length = 20)
    private String phone;

    @Column(length = 254)
    private String email;

    @Column(length = 500)
    private String address;

    @Column(name = "gst_number", length = 15)
    private String gstNumber;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    @Setter(AccessLevel.NONE)
    private Instant createdAt;

    @Column(
            name = "updated_at",
            nullable = false
    )
    @Setter(AccessLevel.NONE)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {

        Instant now = Instant.now();

        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {

        this.updatedAt = Instant.now();
    }
}
