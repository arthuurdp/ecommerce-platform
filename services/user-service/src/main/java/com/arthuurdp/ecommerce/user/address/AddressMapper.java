package com.arthuurdp.ecommerce.user.address;

import org.springframework.stereotype.Component;

import com.arthuurdp.ecommerce.user.address.dto.AddressResponse;

@Component
public class AddressMapper {
    public AddressResponse toResponse(Address address) {
        return new AddressResponse(
            address.getId(), 
            address.getRecipient(),
            address.getLine1(),
            address.getLine2(),
            address.getCity(),
            address.getRegion(),
            address.getPostalCode(),
            address.getCountry(),
            address.getCreatedAt(),
            address.getUpdatedAt()
        );
    }
}
