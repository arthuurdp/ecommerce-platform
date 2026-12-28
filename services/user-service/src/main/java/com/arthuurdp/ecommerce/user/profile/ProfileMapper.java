package com.arthuurdp.ecommerce.user.profile;

import org.springframework.stereotype.Component;

import com.arthuurdp.ecommerce.user.profile.dto.ProfileResponse;

@Component
public class ProfileMapper {
    public ProfileResponse toResponse(Profile profile) {
        return new ProfileResponse(
            profile.getUserId(),
            profile.getFullName(), 
            profile.getPhone(),
            profile.getCreatedAt(),
            profile.getUpdatedAt()
        );
    }
}
