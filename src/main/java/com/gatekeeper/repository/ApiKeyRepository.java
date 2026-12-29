package com.gatekeeper.repository;

import com.gatekeeper.model.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    Optional<ApiKey> findByKeyValue(String keyValue);

    Optional<ApiKey> findByKeyValueAndActiveTrue(String keyValue);

    /**
     * Bumps the usage counter in a single UPDATE so concurrent requests on the
     * same key cannot overwrite each other's increments.
     */
    @Modifying
    @Transactional
    @Query("UPDATE ApiKey k SET k.totalRequests = k.totalRequests + 1, k.lastUsedAt = :now "
            + "WHERE k.keyValue = :keyValue")
    int incrementUsage(@Param("keyValue") String keyValue, @Param("now") LocalDateTime now);
}
