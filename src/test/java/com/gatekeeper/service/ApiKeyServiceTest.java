package com.gatekeeper.service;

import com.gatekeeper.dto.ApiKeyRequest;
import com.gatekeeper.dto.ApiKeyResponse;
import com.gatekeeper.exception.ApiKeyNotFoundException;
import com.gatekeeper.model.ApiKey;
import com.gatekeeper.repository.ApiKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ApiKeyServiceTest {

    private ApiKeyRepository repository;
    private ApiKeyService service;

    @BeforeEach
    void setUp() {
        repository = mock(ApiKeyRepository.class);
        when(repository.save(any(ApiKey.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new ApiKeyService(repository);
    }

    private static ApiKeyRequest request(String name, String owner, String tier) {
        ApiKeyRequest r = new ApiKeyRequest();
        r.setName(name);
        r.setOwner(owner);
        r.setTier(tier);
        return r;
    }

    private static ApiKey existingKey(String tier, int limit) {
        ApiKey key = new ApiKey();
        key.setId(7L);
        key.setKeyValue("gk_existing");
        key.setName("old");
        key.setOwner("alice");
        key.setTier(tier);
        key.setRateLimit(limit);
        return key;
    }

    @Test
    void generateKeyDefaultsToFreeTierWhenNoneGiven() {
        ApiKeyResponse res = service.generateKey(request("app", "alice", null));

        assertThat(res.getTier()).isEqualTo("FREE");
        assertThat(res.getRateLimit()).isEqualTo(100);
        assertThat(res.getKeyValue()).startsWith("gk_").hasSize(35);
    }

    @Test
    void generateKeyAcceptsTierCaseInsensitively() {
        ApiKeyResponse res = service.generateKey(request("app", "alice", " pro "));

        assertThat(res.getTier()).isEqualTo("PRO");
        assertThat(res.getRateLimit()).isEqualTo(1000);
    }

    @Test
    void generateKeyRejectsUnknownTierWithoutSaving() {
        assertThatThrownBy(() -> service.generateKey(request("app", "alice", "gold")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown tier 'gold'");
        verify(repository, never()).save(any());
    }

    @Test
    void generatedKeysAreUnique() {
        String a = service.generateKey(request("a", "x", null)).getKeyValue();
        String b = service.generateKey(request("b", "x", null)).getKeyValue();
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void updateKeyChangesTierAndLimitTogether() {
        when(repository.findById(7L)).thenReturn(Optional.of(existingKey("FREE", 100)));

        ApiKeyResponse res = service.updateKey(7L, request(null, null, "enterprise"));

        assertThat(res.getTier()).isEqualTo("ENTERPRISE");
        assertThat(res.getRateLimit()).isEqualTo(10000);
        assertThat(res.getName()).isEqualTo("old");
    }

    @Test
    void updateKeyRejectsUnknownTierAndKeepsOldValues() {
        ApiKey key = existingKey("PRO", 1000);
        when(repository.findById(7L)).thenReturn(Optional.of(key));

        assertThatThrownBy(() -> service.updateKey(7L, request(null, null, "gold")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(key.getTier()).isEqualTo("PRO");
        assertThat(key.getRateLimit()).isEqualTo(1000);
        verify(repository, never()).save(any());
    }

    @Test
    void missingKeyRaisesNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getKeyById(99L)).isInstanceOf(ApiKeyNotFoundException.class);
        assertThatThrownBy(() -> service.revokeKey(99L)).isInstanceOf(ApiKeyNotFoundException.class);
        assertThatThrownBy(() -> service.updateKey(99L, request("n", null, null)))
                .isInstanceOf(ApiKeyNotFoundException.class)
                .hasMessage("API key 99 not found");
    }

    @Test
    void revokeKeyDeactivatesIt() {
        ApiKey key = existingKey("FREE", 100);
        when(repository.findById(7L)).thenReturn(Optional.of(key));

        service.revokeKey(7L);

        ArgumentCaptor<ApiKey> saved = ArgumentCaptor.forClass(ApiKey.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().isActive()).isFalse();
    }

    @Test
    void recordUsageUsesAtomicIncrement() {
        service.recordUsage("gk_existing");

        verify(repository).incrementUsage(eq("gk_existing"), any(LocalDateTime.class));
        verify(repository, never()).save(any());
    }
}
