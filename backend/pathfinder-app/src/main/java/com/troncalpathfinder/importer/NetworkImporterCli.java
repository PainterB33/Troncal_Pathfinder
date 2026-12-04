package com.troncalpathfinder.importer;

import java.io.IOException;
import java.nio.file.Path;

public final class NetworkImporterCli {
    private NetworkImporterCli() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            throw usageError();
        }
        if (args[0].equals("compare-random")) {
            if (args.length > 5) throw usageError();
            Path stations = args.length > 1 ? Path.of(args[1])
                    : Path.of("data", "raw", "Estaciones_Troncales_de_TRANSMILENIO.csv");
            Path traces = args.length > 2 ? Path.of(args[2])
                    : Path.of("data", "raw", "Trazados_Troncales_de_TRANSMILENIO.geojson");
            Path links = args.length > 3 ? Path.of(args[3]) : Path.of("data", "network_links.csv");
            Path output = args.length > 4 ? Path.of(args[4]) : Path.of("docs", "results", "random-pairs.md");
            new CompareRandomCli().writeReport(stations, traces, links, output);
            System.out.printf("Wrote random-pair results to %s%n", output);
            return;
        }
        if (!args[0].equals("generate-link-candidates") || args.length > 4) {
            throw usageError();
        }

        Path stations = args.length > 1
                ? Path.of(args[1])
                : Path.of("data", "raw", "Estaciones_Troncales_de_TRANSMILENIO.csv");
        Path traces = args.length > 2
                ? Path.of(args[2])
                : Path.of("data", "raw", "Trazados_Troncales_de_TRANSMILENIO.geojson");
        Path output = args.length > 3
                ? Path.of(args[3])
                : Path.of("data", "network_links.candidates.csv");

        int candidateCount = new NetworkImporter().writeLinkCandidates(stations, traces, output);
        System.out.printf("Wrote %d link candidates to %s%n", candidateCount, output);
    }

    private static IllegalArgumentException usageError() {
        return new IllegalArgumentException("Usage: generate-link-candidates [stations.csv] [traces.geojson] [output.csv]"
                + System.lineSeparator()
                + "   or: compare-random [stations.csv] [traces.geojson] [network_links.csv] [output.md]");
    }
}
