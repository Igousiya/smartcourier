package org.sc.pricingservice.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.sc.common.security.AccessTokenParser;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Resolves bearer tokens the same way as the API gateway: RFC 6750 {@code Authorization}, then
 * {@code X-Access-Token} and other fallbacks (gateway duplicates the JWT there when proxies strip {@code Authorization}).
 */
@Component
public class PricingBearerTokenResolver implements BearerTokenResolver {

    private final DefaultBearerTokenResolver delegate = createDelegate();

    private static DefaultBearerTokenResolver createDelegate() {
        DefaultBearerTokenResolver d = new DefaultBearerTokenResolver();
        d.setAllowUriQueryParameter(true);
        return d;
    }

    @Override
    public String resolve(HttpServletRequest request) {
        String fromDefault = delegate.resolve(request);
        if (StringUtils.hasText(fromDefault)) {
            return fromDefault;
        }
        for (String name :
                java.util.List.of("X-Access-Token", "X-Authorization", "Authorisation", "access-token", "ACCESS_TOKEN")) {
            String raw = request.getHeader(name);
            String v = AccessTokenParser.parse(raw);
            if (StringUtils.hasText(v)) {
                return v;
            }
        }
        for (String param : new String[] {"access_token", "token"}) {
            String v = AccessTokenParser.parse(request.getParameter(param));
            if (StringUtils.hasText(v)) {
                return v;
            }
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie c : cookies) {
                if ("access_token".equals(c.getName())) {
                    String v = AccessTokenParser.parse(c.getValue());
                    if (StringUtils.hasText(v)) {
                        return v;
                    }
                }
            }
        }
        return null;
    }
}
