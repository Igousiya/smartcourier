package org.sc.common.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AccessTokenParserTest {

    private static final String SAMPLE =
            "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUE0nS6l0E";

    @Test
    void parseBearerHeader_returnsCompactJwt() {
        assertThat(AccessTokenParser.parse("Bearer " + SAMPLE)).isEqualTo(SAMPLE);
    }

    @Test
    void parseRawJwt_returnsSame() {
        assertThat(AccessTokenParser.parse(SAMPLE)).isEqualTo(SAMPLE);
    }

    @Test
    void parseBlank_returnsNull() {
        assertThat(AccessTokenParser.parse(null)).isNull();
        assertThat(AccessTokenParser.parse("   ")).isNull();
    }

    @Test
    void parseNonJwt_returnsNull() {
        assertThat(AccessTokenParser.parse("Basic abc")).isNull();
    }
}
