package com.arthuurdp.ecommerce.user.address;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AddressRepository extends JpaRepository<Address, UUID>{
    List<Address> findByProfileUserIdOrderByCreatedAtAscIdAsc(UUID userId);
    Optional<Address> findByIdAndProfileUserId(UUID id, UUID userId);
}
