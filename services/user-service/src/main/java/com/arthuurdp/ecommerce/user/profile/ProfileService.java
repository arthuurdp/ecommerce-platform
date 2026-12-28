package com.arthuurdp.ecommerce.user.profile;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.arthuurdp.ecommerce.user.profile.dto.UpdateProfileRequest;
import com.arthuurdp.ecommerce.user.shared.exceptions.ResourceNotFoundException;

@Service
public class ProfileService {
    private final ProfileRepository profileRepository;

    public ProfileService(ProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    public Profile getByUserId(UUID userId) {
        return profileRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("Profile", "userId", userId));
    }

    @Transactional
    public Profile update(UUID userId, UpdateProfileRequest request) {
        Profile profile = getByUserId(userId);
        profile.setFullName(request.fullName());
        profile.setPhone(request.phone());
        return profileRepository.save(profile);
    }

    @Transactional
    public void createIfMissing(UUID userId) {
        profileRepository.insertIfMissing(userId);
    }
}
