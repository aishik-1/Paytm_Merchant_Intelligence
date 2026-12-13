package com.example.merchantintelligence.repository;

import com.example.merchantintelligence.model.MerchantUser;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantUserRepository extends JpaRepository<MerchantUser, Long> {

  Optional<MerchantUser> findByGoogleSub(String googleSub);

  Optional<MerchantUser> findByEmailIgnoreCase(String email);
}
