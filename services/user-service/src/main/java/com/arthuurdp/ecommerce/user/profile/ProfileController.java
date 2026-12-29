package com.arthuurdp.ecommerce.user.profile;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.arthuurdp.ecommerce.user.profile.dto.ProfileResponse;
import com.arthuurdp.ecommerce.user.profile.dto.UpdateProfileRequest;
import com.arthuurdp.ecommerce.user.security.CurrentUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/v1/users/me")
public class ProfileController {
    private final ProfileService profileService;
    private final ProfileMapper profileMapper;

    public ProfileController(ProfileService profileService, ProfileMapper profileMapper) {
        this.profileService = profileService;
        this.profileMapper = profileMapper;
    }

    @GetMapping
    public ResponseEntity<ProfileResponse> getProfile(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(profileMapper.toResponse(profileService.getByUserId(CurrentUser.id(jwt))));
    }

    @PutMapping
    public ResponseEntity<ProfileResponse> update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(profileMapper.toResponse(profileService.update(CurrentUser.id(jwt), request)));
    }
}
