package com.arthuurdp.ecommerce.user.profile.event;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.arthuurdp.ecommerce.user.event.ProcessedEventRepository;
import com.arthuurdp.ecommerce.user.profile.ProfileService;

@Component
public class UserRegisteredHandler {
    private final ProfileService profileService;
    private final ProcessedEventRepository processedEventRepository;

    public UserRegisteredHandler(ProfileService profileService, ProcessedEventRepository processedEventRepository) {
        this.profileService = profileService;
        this.processedEventRepository = processedEventRepository;
    }
    
    @Transactional
    public void handle(UUID eventId, UserRegistered event) {
        if (!processedEventRepository.markProcessed(eventId)) return;
        profileService.createIfMissing(event.userId());
    }
}
