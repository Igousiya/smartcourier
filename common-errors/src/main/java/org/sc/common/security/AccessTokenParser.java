package org.sc.common.security;

import org.springframework.util.StringUtils;

/**
 * Extracts a compact JWT from an {@code Authorization} header value or from a raw token string
 * (e.g. {@code access_token} cookie). Accepts {@code Bearer &lt;jwt&gt;} (case-insensitive), repeated
 * {@code Bearer} prefixes, UTF-8 BOM, JSON-style surrounding quotes, optional internal whitespace
 * stripped once, and JWS (3 segments) or JWE-style (5+ segments) compact tokens.
 */
public final class AccessTokenParser {

    private AccessTokenParser() {
    }

    /**
     * @param authorizationOrRawToken full {@code Authorization} header value, or a cookie / query token string
     * @return trimmed compact JWT, or {@code null} if missing / not a plausible JWT
     */
    public static String parse(String authorizationOrRawToken) {
        if (!StringUtils.hasText(authorizationOrRawToken)) {
            return null;
        }
        String parsed = parseOnce(authorizationOrRawToken);
        if (parsed != null) {
            return parsed;
        }
        String collapsed = authorizationOrRawToken.replaceAll("\\s+", "");
        if (!collapsed.equals(authorizationOrRawToken.trim())) {
            return parseOnce(collapsed);
        }
        return null;
    }

    private static String parseOnce(String authorizationOrRawToken) {
        String h = stripBom(authorizationOrRawToken.trim());
        String candidate = peelBearerPrefixes(h);
        if (!StringUtils.hasText(candidate)) {
            return null;
        }
        candidate = stripSurroundingQuotes(candidate).trim();
        if (!StringUtils.hasText(candidate)) {
            return null;
        }
        return looksLikeJwt(candidate) ? candidate : null;
    }

    private static String stripBom(String s) {
        if (!s.isEmpty() && s.charAt(0) == '\uFEFF') {
            return s.substring(1).trim();
        }
        return s;
    }

    private static String stripSurroundingQuotes(String s) {
        String x = s.trim();
        if (x.length() >= 2 && x.startsWith("\"") && x.endsWith("\"")) {
            return x.substring(1, x.length() - 1).trim();
        }
        if (x.length() >= 2 && x.startsWith("'") && x.endsWith("'")) {
            return x.substring(1, x.length() - 1).trim();
        }
        return x;
    }

    private static String peelBearerPrefixes(String s) {
        String x = s.trim();
        for (int i = 0; i < 4; i++) {
            if (x.length() >= 7 && x.regionMatches(true, 0, "Bearer ", 0, 7)) {
                x = x.substring(7).trim();
            } else {
                break;
            }
        }
        return x;
    }

    /**
     * JWS: three Base64URL segments (two dots). JWE and some extensions: more segments.
     * Rejects values with spaces (so {@code Basic …} / {@code Digest …} are not treated as JWT).
     */
    private static boolean looksLikeJwt(String s) {
        if (s.indexOf(' ') >= 0 || s.length() < 20) {
            return false;
        }
        int dots = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '.') {
                dots++;
            }
        }
        if (dots < 2 || dots > 10) {
            return false;
        }
        return isBase64UrlDotString(s);
    }

    private static boolean isBase64UrlDotString(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '.' || c == '-' || c == '_' || c == '=') {
                continue;
            }
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                continue;
            }
            return false;
        }
        return true;
    }
}
