package com.troncalpathfinder.api;

final class AlgorithmMismatchException extends RuntimeException {
    AlgorithmMismatchException() {
        super("Dijkstra and A* returned inconsistent results");
    }
}
