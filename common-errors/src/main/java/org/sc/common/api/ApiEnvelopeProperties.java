package org.sc.common.api;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * When {@code enabled} is true (default), servlet controllers wrap successful JSON bodies in {@link ApiSuccessResponse}.
 */
@ConfigurationProperties(prefix = "sc.api.envelope")
public class ApiEnvelopeProperties {

    /**
     * Turn off to return legacy unwrapped bodies (e.g. integration tests, third-party clients).
     */
    private boolean enabled = true;

    /**
     * When false, the success envelope omits {@code message} (notification-style clients rely on {@code code} only).
     */
    private boolean includeMessage = true;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isIncludeMessage() {
        return includeMessage;
    }

    public void setIncludeMessage(boolean includeMessage) {
        this.includeMessage = includeMessage;
    }
}
