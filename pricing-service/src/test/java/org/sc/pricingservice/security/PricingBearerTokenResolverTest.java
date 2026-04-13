package org.sc.pricingservice.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class PricingBearerTokenResolverTest {

    private static final String SAMPLE =
            "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUE0nS6l0E";

    private final PricingBearerTokenResolver resolver = new PricingBearerTokenResolver();

    @Test
    void resolvesBearerFromAuthorization() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + SAMPLE);
        assertThat(resolver.resolve(req)).isEqualTo(SAMPLE);
    }

    @Test
    void resolvesFromXAccessTokenHeader() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("X-Access-Token", SAMPLE);
        assertThat(resolver.resolve(req)).isEqualTo(SAMPLE);
    }

    @Test
    void resolvesFromAccessTokenQueryParam() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setParameter("access_token", SAMPLE);
        assertThat(resolver.resolve(req)).isEqualTo(SAMPLE);
    }
}
