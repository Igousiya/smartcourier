package org.sc.pricingservice.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HaversineDistanceCalculatorTest {

    @Test
    void knownRoughDistanceDelhiToMumbai() {
        GeoPoint delhi = new GeoPoint(28.6139, 77.2090);
        GeoPoint mumbai = new GeoPoint(19.0760, 72.8777);
        double km = HaversineDistanceCalculator.kilometers(delhi, mumbai);
        assertThat(km).isBetween(1100.0, 1250.0);
    }

    @Test
    void samePointIsZero() {
        GeoPoint p = new GeoPoint(12.97, 77.59);
        assertThat(HaversineDistanceCalculator.kilometers(p, p)).isZero();
    }
}
