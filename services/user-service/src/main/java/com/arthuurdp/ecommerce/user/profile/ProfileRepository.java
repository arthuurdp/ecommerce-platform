package com.arthuurdp.ecommerce.user.profile;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProfileRepository extends JpaRepository<Profile, UUID>{
    @Modifying
    @Query(nativeQuery = true, value = """
        insert into profiles (user_id) values (:userId) on conflict do nothing
        """)
    void insertIfMissing(@Param("userId") UUID userId);
}
