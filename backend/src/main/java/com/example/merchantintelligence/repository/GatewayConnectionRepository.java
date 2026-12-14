package com.example.merchantintelligence.repository;

import com.example.merchantintelligence.model.GatewayConnection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GatewayConnectionRepository extends JpaRepository<GatewayConnection, Long> {

  List<GatewayConnection> findByOwnerSubOrderByCreatedAtDesc(String ownerSub);

  Optional<GatewayConnection> findByOwnerSubAndMerchantId(String ownerSub, String merchantId);

  boolean existsByMerchantIdAndOwnerSubNot(String merchantId, String ownerSub);
}
