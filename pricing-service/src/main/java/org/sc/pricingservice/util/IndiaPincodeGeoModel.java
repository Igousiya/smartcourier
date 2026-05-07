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
     * Maps a 6-digit Indian PIN to an approximate geographic coordinate.
     *
     * <p>Strategy: the first digit of an Indian pincode identifies the postal zone, each
     * corresponding to a well-known region.  We place zone centroids at real-world
     * lat/lon averages for that zone, then spread remaining digits within ±2.5° of that
     * centroid.  This guarantees:
     * <ul>
     *   <li>Same pincode → identical point → 0 km distance.</li>
     *   <li>Nearby pincodes (same zone, similar suffix) → a few km.</li>
     *   <li>Cross-zone pincodes → hundreds to ~1 800 km (proportional to real geography).</li>
     * </ul>
     *
     * <p>Zone map (first digit → region):
     * <pre>
     *  1 → Delhi/Haryana/Punjab/HP/UP (West) : ~28.6°N 77.2°E
     *  2 → UP/Uttarakhand                     : ~26.8°N 80.9°E
     *  3 → Rajasthan/Gujarat                  : ~24.6°N 73.0°E
     *  4 → Maharashtra/MP/CG                  : ~19.1°N 75.8°E
     *  5 → Karnataka/AP/Telangana             : ~15.3°N 78.5°E
     *  6 → Tamil Nadu/Kerala                  : ~11.0°N 77.0°E
     *  7 → West Bengal/NE states              : ~22.6°N 88.4°E
     *  8 → Bihar/Jharkhand/Odisha             : ~23.0°N 85.3°E
     *  9 → AP/Hyderabad (some) / misc         : ~17.4°N 78.5°E
     * </pre>
     */
    public GeoPoint coordinateFromPincode(String pincode) {
        int p = Integer.parseInt(pincode.trim());
        int zone = p / 100_000;           // first digit (1-9)
        if (zone < 1 || zone > 9) zone = 5;  // safe fallback

        // Zone centroids (index 1-9; index 0 unused)
        double[] latCenter = { 0, 28.6, 26.8, 24.6, 19.1, 15.3, 11.0, 22.6, 23.0, 17.4 };
        double[] lonCenter = { 0, 77.2, 80.9, 73.0, 75.8, 78.5, 77.0, 88.4, 85.3, 78.5 };

        // Remaining 5 digits drive intra-zone spread
        int rem   = p % 100_000;           // 0 – 99 999
        int latPart = (rem / 1_000) % 100; // 0 – 99  → latitude  axis
        int lonPart =  rem % 1_000;        // 0 – 999 → longitude axis

        // ±2.5° spread within each zone keeps nearby PINs close while
        // giving measurable separation between districts/cities
        double lat = latCenter[zone] + (latPart / 99.0)  * 5.0 - 2.5;
        double lon = lonCenter[zone] + (lonPart / 999.0) * 5.0 - 2.5;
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
