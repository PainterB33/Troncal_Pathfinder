package com.troncalpathfinder.graphload;

import com.troncalpathfinder.core.Graph;
import com.troncalpathfinder.core.Heuristic;

/** Admissible straight-line travel-time estimate, in integer seconds. */
public final class HaversineHeuristic implements Heuristic {
    private static final double EARTH_RADIUS_METERS = 6_371_000;

    private final Graph graph;
    private final double rideSpeedMetersPerSecond;

    public HaversineHeuristic(Graph graph, double rideSpeedKmh) {
        if (graph == null) throw new NullPointerException("graph");
        if (!Double.isFinite(rideSpeedKmh) || rideSpeedKmh <= 0) {
            throw new IllegalArgumentException("Ride speed must be a positive finite value");
        }
        this.graph = graph;
        this.rideSpeedMetersPerSecond = rideSpeedKmh / 3.6;
    }

    @Override
    public int estimateSeconds(int node, int goal) {
        double distanceMeters = haversineMeters(
                graph.latitudeAt(node), graph.longitudeAt(node),
                graph.latitudeAt(goal), graph.longitudeAt(goal));
        double estimate = Math.floor(distanceMeters / rideSpeedMetersPerSecond);
        if (estimate > Integer.MAX_VALUE) {
            throw new ArithmeticException("Heuristic estimate exceeds integer seconds range");
        }
        return (int) estimate;
    }

    public static double haversineMeters(double latitude1, double longitude1,
                                         double latitude2, double longitude2) {
        double lat1 = Math.toRadians(latitude1);
        double lat2 = Math.toRadians(latitude2);
        double deltaLat = lat2 - lat1;
        double deltaLon = Math.toRadians(longitude2 - longitude1);
        double sinLat = Math.sin(deltaLat / 2);
        double sinLon = Math.sin(deltaLon / 2);
        double a = sinLat * sinLat + Math.cos(lat1) * Math.cos(lat2) * sinLon * sinLon;
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(Math.min(1, a)));
    }
}
