package com.arthuurdp.ecommerce.user.address;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.arthuurdp.ecommerce.user.address.dto.AddressRequest;
import com.arthuurdp.ecommerce.user.profile.ProfileService;
import com.arthuurdp.ecommerce.user.shared.exceptions.ResourceNotFoundException;

@Service
public class AddressService {
    private final AddressRepository addressRepository;
    private final ProfileService profileService;

    public AddressService(AddressRepository addressRepository, ProfileService profileService) {
        this.addressRepository = addressRepository;
        this.profileService = profileService;
    }

    public Address getById(UUID userId, UUID id) {
        return addressRepository.findByIdAndProfileUserId(id, userId).orElseThrow(() -> new ResourceNotFoundException("Address", "id", id));
    }

    public List<Address> getAll(UUID userId) {
        return addressRepository.findByProfileUserIdOrderByCreatedAtAscIdAsc(userId);
    }

    @Transactional
    public Address create(UUID userId, AddressRequest request) {
        return addressRepository.save(new Address(profileService.getByUserId(userId), request.recipient(), request.line1(), request.line2(), request.city(), request.region(), request.postalCode(), request.country()));
    }

    @Transactional
    public Address update(UUID userId, UUID id, AddressRequest request) {
        Address address = getById(userId, id);
        address.setRecipient(request.recipient());
        address.setLine1(request.line1());
        address.setLine2(request.line2());
        address.setCity(request.city());
        address.setRegion(request.region());
        address.setPostalCode(request.postalCode());
        address.setCountry(request.country());
        return addressRepository.save(address);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        addressRepository.delete(getById(userId, id));
    }
}
