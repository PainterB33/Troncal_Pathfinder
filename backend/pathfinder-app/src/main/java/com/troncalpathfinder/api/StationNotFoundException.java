package com.troncalpathfinder.api;

final class StationNotFoundException extends RuntimeException {
    StationNotFoundException(int stationId) {
        super("Station " + stationId + " does not exist");
    }
}
