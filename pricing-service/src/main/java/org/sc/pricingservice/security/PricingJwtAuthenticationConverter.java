package org.sc.pricingservice.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Maps auth-service JWT {@code roles} claim to {@link GrantedAuthority} list compatible with
 * {@code hasAuthority('ADMIN')} and {@code hasAuthority('ROLE_ADMIN')}.
 */
public final class PricingJwtAuthenticationConverter {

    private PricingJwtAuthenticationConverter() {
    }

    public static JwtAuthenticationConverter converter(ObjectMapper objectMapper) {
        JwtAuthenticationConverter c = new JwtAuthenticationConverter();
        c.setJwtGrantedAuthoritiesConverter(new RolesClaimAuthoritiesConverter(objectMapper));
        return c;
    }

    private static final class RolesClaimAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

        private static final Logger log = LoggerFactory.getLogger(RolesClaimAuthoritiesConverter.class);

        private final ObjectMapper objectMapper;

        private RolesClaimAuthoritiesConverter(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public Collection<GrantedAuthority> convert(Jwt jwt) {
            Object raw = jwt.getClaim("roles");
            if (raw == null) {
                raw = jwt.getClaim("authorities");
            }
            List<String> roles = roleCodesFromClaim(raw);
            List<GrantedAuthority> out = new ArrayList<>();
            for (String role : roles) {
                out.add(new SimpleGrantedAuthority(role));
                if (!role.startsWith("ROLE_")) {
                    out.add(new SimpleGrantedAuthority("ROLE_" + role));
                }
            }
            return out;
        }

        private List<String> roleCodesFromClaim(Object rolesClaim) {
            if (rolesClaim == null) {
                return List.of();
            }
            if (rolesClaim instanceof String s) {
                String t = s.trim();
                if (t.isEmpty()) {
                    return List.of();
                }
                if (t.startsWith("[")) {
                    try {
                        return objectMapper.readValue(t, new TypeReference<List<String>>() {});
                    } catch (JsonProcessingException e) {
                        log.warn("Could not parse roles JSON string from JWT: {}", e.getMessage());
                        return List.of();
                    }
                }
                return java.util.Arrays.stream(t.split(","))
                        .map(String::trim)
                        .filter(x -> !x.isEmpty())
                        .collect(Collectors.toList());
            }
            if (rolesClaim instanceof Collection<?> coll) {
                return coll.stream()
                        .filter(java.util.Objects::nonNull)
                        .map(Object::toString)
                        .map(String::trim)
                        .filter(x -> !x.isEmpty())
                        .collect(Collectors.toList());
            }
            String one = rolesClaim.toString().trim();
            return one.isEmpty() ? List.of() : List.of(one);
        }
    }
}
