package com.troncalpathfinder.importer;

import java.util.List;
import java.util.Objects;

public record NetworkDefinition(
        List<Station> stations,
        List<Trunk> trunks,
        List<RideConnection> rides,
        List<TransferConnection> transfers) {

    public NetworkDefinition {
        stations = List.copyOf(stations);
        trunks = List.copyOf(trunks);
        rides = List.copyOf(rides);
        transfers = List.copyOf(transfers);
    }

    public NetworkDefinition(List<Station> stations, List<Trunk> trunks, List<RideConnection> rides) {
        this(stations, trunks, rides, List.of());
    }

    public record Station(
            int id,
            String name,
            String nameNorm,
            double latitude,
            double longitude,
            String trunkLetter,
            String traceId,
            int operatingStage) {

        public Station {
            if (id <= 0) {
                throw new IllegalArgumentException("Station id must be positive");
            }
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(nameNorm, "nameNorm");
            Objects.requireNonNull(trunkLetter, "trunkLetter");
            Objects.requireNonNull(traceId, "traceId");
            if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90) {
                throw new IllegalArgumentException("Station latitude is invalid");
            }
            if (!Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
                throw new IllegalArgumentException("Station longitude is invalid");
            }
            if (operatingStage < 1 || operatingStage > 4) {
                throw new IllegalArgumentException("Operating stage must be between 1 and 4");
            }
        }

        public boolean closedByDataset() {
            return operatingStage == 3 || operatingStage == 4;
        }
    }

    public record Trunk(String letter, String name, String color) {
        public Trunk {
            Objects.requireNonNull(letter, "letter");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(color, "color");
        }
    }

    public record RideConnection(
            int fromStationId,
            int toStationId,
            String trunkLetter,
            int distanceMeters) {

        public RideConnection {
            if (fromStationId <= 0 || fromStationId >= toStationId) {
                throw new IllegalArgumentException("Ride station ids must be positive and ordered");
            }
            Objects.requireNonNull(trunkLetter, "trunkLetter");
            if (distanceMeters <= 0) {
                throw new IllegalArgumentException("Ride distance must be positive");
            }
        }

    }

    public record TransferConnection(int fromStationId, int toStationId, int distanceMeters) {
        public TransferConnection {
            if (fromStationId <= 0 || fromStationId >= toStationId) {
                throw new IllegalArgumentException("Transfer station ids must be positive and ordered");
            }
            if (distanceMeters <= 0) {
                throw new IllegalArgumentException("Transfer distance must be positive");
            }
        }
    }
}
