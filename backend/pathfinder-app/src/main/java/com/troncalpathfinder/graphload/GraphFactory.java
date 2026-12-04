package com.troncalpathfinder.graphload;

import com.troncalpathfinder.core.EdgeKind;
import com.troncalpathfinder.core.Graph;
import com.troncalpathfinder.core.GraphBuilder;
import com.troncalpathfinder.importer.NetworkDefinition;
import com.troncalpathfinder.importer.NetworkDefinition.Station;
import java.util.HashSet;
import java.util.Set;

/** Converts the imported network model into the immutable algorithm graph. */
public final class GraphFactory {
    private static final double WALK_SPEED_METERS_PER_SECOND = 1.2;

    private final double rideSpeedKmh;
    private final int dwellSeconds;

    public GraphFactory(double rideSpeedKmh, int dwellSeconds) {
        if (!Double.isFinite(rideSpeedKmh) || rideSpeedKmh <= 0) {
            throw new IllegalArgumentException("Ride speed must be a positive finite value");
        }
        if (dwellSeconds < 0) throw new IllegalArgumentException("Dwell time cannot be negative");
        this.rideSpeedKmh = rideSpeedKmh;
        this.dwellSeconds = dwellSeconds;
    }

    public Graph create(NetworkDefinition network) {
        if (network == null) throw new NullPointerException("network");
        GraphBuilder builder = new GraphBuilder();
        Set<Integer> stationIds = new HashSet<>();
        for (Station station : network.stations()) {
            if (!stationIds.add(station.id())) {
                throw new IllegalArgumentException("Duplicate station id: " + station.id());
            }
            builder.addNode(station.id(), station.latitude(), station.longitude());
        }

        for (NetworkDefinition.RideConnection ride : network.rides()) {
            requireStations(stationIds, ride.fromStationId(), ride.toStationId());
            int seconds = rideSeconds(ride.distanceMeters());
            builder.addEdge(ride.fromStationId(), ride.toStationId(), EdgeKind.RIDE, seconds);
        }
        for (NetworkDefinition.TransferConnection transfer : network.transfers()) {
            requireStations(stationIds, transfer.fromStationId(), transfer.toStationId());
            int seconds = walkSeconds(transfer.distanceMeters());
            builder.addEdge(transfer.fromStationId(), transfer.toStationId(), EdgeKind.TRANSFER, seconds);
        }
        return builder.build();
    }

    private int rideSeconds(int distanceMeters) {
        double seconds = Math.round(distanceMeters / (rideSpeedKmh / 3.6)) + (double) dwellSeconds;
        return toPositiveSeconds(seconds, "ride");
    }

    private static int walkSeconds(int distanceMeters) {
        double seconds = Math.round(distanceMeters / WALK_SPEED_METERS_PER_SECOND);
        return toPositiveSeconds(seconds, "transfer walk");
    }

    private static int toPositiveSeconds(double seconds, String description) {
        if (!Double.isFinite(seconds) || seconds <= 0 || seconds > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid " + description + " duration in seconds: " + seconds);
        }
        return (int) seconds;
    }

    private static void requireStations(Set<Integer> stationIds, int from, int to) {
        if (!stationIds.contains(from) || !stationIds.contains(to)) {
            throw new IllegalArgumentException("Connection references unknown station: " + from + "-" + to);
        }
    }
}
