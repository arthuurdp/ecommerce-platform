package com.arthuurdp.ecommerce.user.address;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.arthuurdp.ecommerce.user.address.dto.AddressRequest;
import com.arthuurdp.ecommerce.user.address.dto.AddressResponse;
import com.arthuurdp.ecommerce.user.security.CurrentUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/v1/users/me/addresses")
public class AddressController {
    private final AddressService addressService;
    private final AddressMapper addressMapper;

    public AddressController(AddressService addressService, AddressMapper addressMapper) {
        this.addressService = addressService;
        this.addressMapper = addressMapper;
    }

    @GetMapping
    public ResponseEntity<List<AddressResponse>> getAll(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(addressService.getAll(CurrentUser.id(jwt)).stream().map(addressMapper::toResponse).toList());
    }

    @GetMapping("/{id}")
    public ResponseEntity<AddressResponse> getById(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(addressMapper.toResponse(addressService.getById(CurrentUser.id(jwt), id)));
    }

    @PostMapping
    public ResponseEntity<AddressResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddressRequest request) {
        Address address = addressService.create(CurrentUser.id(jwt), request);
        return ResponseEntity.created(URI.create("/v1/users/me/addresses/" + address.getId())).body(addressMapper.toResponse(address));
    }

    @PutMapping("{id}")
    public ResponseEntity<AddressResponse> update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody AddressRequest request) {
        return ResponseEntity.ok(addressMapper.toResponse(addressService.update(CurrentUser.id(jwt), id, request)));
    }

    @DeleteMapping("{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        addressService.delete(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
