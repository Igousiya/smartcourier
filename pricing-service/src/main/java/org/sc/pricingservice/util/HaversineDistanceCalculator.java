package org.sc.pricingservice.util;

/**
 * Great-circle distance between two points on Earth (WGS84 sphere approximation).
 */
public final class HaversineDistanceCalculator {

    private static final double EARTH_RADIUS_KM = 6371.0088;

    private HaversineDistanceCalculator() {
    }

    public static double kilometers(GeoPoint a, GeoPoint b) {
        double lat1 = Math.toRadians(a.latitudeDeg());
        double lat2 = Math.toRadians(b.latitudeDeg());
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(b.longitudeDeg() - a.longitudeDeg());

        double sinHalfLat = Math.sin(dLat / 2);
        double sinHalfLon = Math.sin(dLon / 2);
        double h = sinHalfLat * sinHalfLat + Math.cos(lat1) * Math.cos(lat2) * sinHalfLon * sinHalfLon;
        double c = 2 * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h));
        return EARTH_RADIUS_KM * c;
    }
}
