package com.gatekeeper.filter;

import com.gatekeeper.model.ApiKey;
import com.gatekeeper.service.ApiKeyService;
import com.gatekeeper.service.RateLimitDecision;
import com.gatekeeper.service.RateLimiterService;
import com.gatekeeper.service.RequestLogService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RateLimitFilterTest {

    private ApiKeyService apiKeyService;
    private RateLimiterService rateLimiterService;
    private RequestLogService requestLogService;
    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        apiKeyService = mock(ApiKeyService.class);
        rateLimiterService = mock(RateLimiterService.class);
        requestLogService = mock(RequestLogService.class);
        filter = new RateLimitFilter(apiKeyService, rateLimiterService, requestLogService);
    }

    private static MockHttpServletRequest gatewayRequest(String apiKey) {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/gateway/orders");
        if (apiKey != null) {
            req.addHeader("X-API-Key", apiKey);
        }
        return req;
    }

    private static ApiKey key(int limit) {
        ApiKey k = new ApiKey();
        k.setKeyValue("gk_live");
        k.setRateLimit(limit);
        return k;
    }

    @Test
    void nonGatewayPathsPassThroughWithoutAKey() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/keys");
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(req, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(req);
        verifyNoInteractions(apiKeyService, rateLimiterService, requestLogService);
    }

    @Test
    void missingKeyIs401AndNeverReachesTheBackend() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(gatewayRequest(null), res, chain);

        assertThat(res.getStatus()).isEqualTo(401);
        assertThat(res.getContentAsString()).contains("Missing X-API-Key");
        verifyNoInteractions(chain, rateLimiterService);
        verify(requestLogService).log(eq("unknown"), eq("GET"), eq("/gateway/orders"), eq(401),
                anyLong(), anyString(), eq(false));
    }

    @Test
    void unknownOrRevokedKeyIs403() throws Exception {
        when(apiKeyService.validateKey("gk_bad")).thenReturn(null);
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(gatewayRequest("gk_bad"), res, chain);

        assertThat(res.getStatus()).isEqualTo(403);
        verifyNoInteractions(chain, rateLimiterService);
        verify(apiKeyService, never()).recordUsage(anyString());
    }

    @Test
    void allowedRequestGetsRateLimitHeadersAndIsCounted() throws Exception {
        when(apiKeyService.validateKey("gk_live")).thenReturn(key(100));
        when(rateLimiterService.tryConsume("gk_live", 100))
                .thenReturn(new RateLimitDecision(true, 100, 99, 0, 36));
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(gatewayRequest("gk_live"), res, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(res.getHeader("X-RateLimit-Limit")).isEqualTo("100");
        assertThat(res.getHeader("X-RateLimit-Remaining")).isEqualTo("99");
        assertThat(res.getHeader("X-RateLimit-Reset")).isEqualTo("36");
        assertThat(res.getHeader("Retry-After")).isNull();
        verify(apiKeyService).recordUsage("gk_live");
        verify(requestLogService).log(eq("gk_live"), eq("GET"), eq("/gateway/orders"), eq(200),
                anyLong(), anyString(), eq(false));
    }

    @Test
    void exhaustedBucketIs429WithRetryAfterAndIsNotCounted() throws Exception {
        when(apiKeyService.validateKey("gk_live")).thenReturn(key(100));
        when(rateLimiterService.tryConsume("gk_live", 100))
                .thenReturn(new RateLimitDecision(false, 100, 0, 7, 36));
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(gatewayRequest("gk_live"), res, chain);

        assertThat(res.getStatus()).isEqualTo(429);
        assertThat(res.getHeader("Retry-After")).isEqualTo("7");
        assertThat(res.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
        verifyNoInteractions(chain);
        verify(apiKeyService, never()).recordUsage(anyString());
        verify(requestLogService).log(eq("gk_live"), eq("GET"), eq("/gateway/orders"), eq(429),
                anyLong(), anyString(), eq(true));
    }

    @Test
    void usesTheKeysOwnTierLimit() throws Exception {
        when(apiKeyService.validateKey("gk_live")).thenReturn(key(10_000));
        when(rateLimiterService.tryConsume(anyString(), anyInt()))
                .thenReturn(new RateLimitDecision(true, 10_000, 9_999, 0, 0));

        filter.doFilter(gatewayRequest("gk_live"), new MockHttpServletResponse(), new MockFilterChain());

        verify(rateLimiterService).tryConsume("gk_live", 10_000);
    }
}
