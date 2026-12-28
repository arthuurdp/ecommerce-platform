package com.arthuurdp.ecommerce.user.profile;

import java.util.UUID;

import com.arthuurdp.ecommerce.user.shared.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "profiles")
public class Profile extends BaseEntity {
    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(length = 120)
    private String fullName;

    @Column(length = 16)
    private String phone;

    public UUID getUserId() {
        return userId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }
}
