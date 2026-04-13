package org.sc.pricingservice.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sc.pricingservice.config.PricingRouteProperties;
import org.springframework.stereotype.Component;

/**
 * Deterministic synthetic coordinates for Indian PINs (demo / load-test friendly) plus optional MOCK km mode.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class IndiaPincodeGeoModel {

    private final PricingRouteProperties properties;

    /**
     * Maps a 6-digit PIN to a point spread across India's approximate bounding box.
     */
    public GeoPoint coordinateFromPincode(String pincode) {
        int p = Integer.parseInt(pincode);
        double lat = 8.0 + (p % 29_000) / 29_000.0 * 28.5;
        double lon = 68.0 + (p / 29_000 % 29_000) / 29_000.0 * 28.5;
        return new GeoPoint(lat, lon);
    }

    public RouteDistanceResult distanceKm(String sourcePincode, String destinationPincode) {
        try {
            if (properties.getDistanceMode() == PricingRouteProperties.DistanceMode.MOCK) {
                int s = Integer.parseInt(sourcePincode);
                int d = Integer.parseInt(destinationPincode);
                int div = Math.max(1, properties.getMockDistanceDivisor());
                double km = Math.abs(s - d) / (double) div;
                return new RouteDistanceResult(Math.max(1.0, km), false);
            }
            GeoPoint a = coordinateFromPincode(sourcePincode);
            GeoPoint b = coordinateFromPincode(destinationPincode);
            return new RouteDistanceResult(HaversineDistanceCalculator.kilometers(a, b), false);
        } catch (Exception e) {
            log.warn("Distance calculation failed for {} -> {}: {}", sourcePincode, destinationPincode, e.getMessage());
            return new RouteDistanceResult(properties.getFallbackDistanceKm(), true);
        }
    }
}
