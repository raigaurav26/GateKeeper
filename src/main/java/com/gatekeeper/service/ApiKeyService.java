package com.gatekeeper.service;

import com.gatekeeper.dto.ApiKeyRequest;
import com.gatekeeper.dto.ApiKeyResponse;
import com.gatekeeper.exception.ApiKeyNotFoundException;
import com.gatekeeper.model.ApiKey;
import com.gatekeeper.model.Tier;
import com.gatekeeper.repository.ApiKeyRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class ApiKeyService {

    private final ApiKeyRepository apiKeyRepository;

    public ApiKeyService(ApiKeyRepository apiKeyRepository) {
        this.apiKeyRepository = apiKeyRepository;
    }

    public ApiKeyResponse generateKey(ApiKeyRequest request) {
        Tier tier = Tier.parse(request.getTier());

        ApiKey apiKey = new ApiKey();
        apiKey.setKeyValue("gk_" + UUID.randomUUID().toString().replace("-", ""));
        apiKey.setName(request.getName());
        apiKey.setOwner(request.getOwner());
        applyTier(apiKey, tier);

        return mapToResponse(apiKeyRepository.save(apiKey));
    }

    public List<ApiKeyResponse> getAllKeys() {
        return apiKeyRepository.findAll().stream().map(this::mapToResponse).toList();
    }

    public ApiKeyResponse getKeyById(Long id) {
        return mapToResponse(findOrThrow(id));
    }

    public ApiKeyResponse updateKey(Long id, ApiKeyRequest request) {
        ApiKey key = findOrThrow(id);

        if (request.getName() != null) key.setName(request.getName());
        if (request.getOwner() != null) key.setOwner(request.getOwner());
        if (request.getTier() != null) applyTier(key, Tier.parse(request.getTier()));

        return mapToResponse(apiKeyRepository.save(key));
    }

    public void revokeKey(Long id) {
        ApiKey key = findOrThrow(id);
        key.setActive(false);
        apiKeyRepository.save(key);
    }

    public ApiKey validateKey(String keyValue) {
        return apiKeyRepository.findByKeyValueAndActiveTrue(keyValue).orElse(null);
    }

    public void recordUsage(String keyValue) {
        apiKeyRepository.incrementUsage(keyValue, LocalDateTime.now());
    }

    private ApiKey findOrThrow(Long id) {
        return apiKeyRepository.findById(id).orElseThrow(() -> new ApiKeyNotFoundException(id));
    }

    private static void applyTier(ApiKey key, Tier tier) {
        key.setTier(tier.name());
        key.setRateLimit(tier.rateLimit());
    }

    private ApiKeyResponse mapToResponse(ApiKey key) {
        return new ApiKeyResponse(
                key.getId(), key.getKeyValue(), key.getName(), key.getOwner(),
                key.getTier(), key.getRateLimit(), key.isActive(),
                key.getCreatedAt(), key.getLastUsedAt(), key.getTotalRequests());
    }
}
