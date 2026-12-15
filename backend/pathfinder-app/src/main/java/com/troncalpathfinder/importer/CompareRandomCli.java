package com.troncalpathfinder.importer;

import com.troncalpathfinder.core.AStar;
import com.troncalpathfinder.core.Bfs;
import com.troncalpathfinder.core.Dijkstra;
import com.troncalpathfinder.core.Graph;
import com.troncalpathfinder.core.SearchOptions;
import com.troncalpathfinder.core.SearchResult;
import com.troncalpathfinder.graphload.GraphFactory;
import com.troncalpathfinder.graphload.HaversineHeuristic;
import com.troncalpathfinder.importer.NetworkDefinition.Station;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Generates reproducible algorithm comparison results for random station pairs. */
public final class CompareRandomCli {
    private static final long SEED = 42L;
    private static final int PAIR_COUNT = 100;
    private static final int WARMUP_PAIR_COUNT = 20;
    private static final int WARMUP_ROUNDS = 5;
    private static final int RIDE_SPEED_KMH = 25;
    private static final int DWELL_SECONDS = 30;
    private static final int DEFAULT_TRANSFER_PENALTY_SECONDS = 300;

    public void writeReport(Path stationsCsv, Path tracesGeoJson, Path linksCsv, Path output) throws IOException {
        NetworkDefinition definition = new NetworkImporter().importFiles(stationsCsv, tracesGeoJson, linksCsv);
        Graph graph = new GraphFactory(RIDE_SPEED_KMH, DWELL_SECONDS).create(definition);
        HaversineHeuristic heuristic = new HaversineHeuristic(graph, RIDE_SPEED_KMH);
        List<Pair> pairs = createPairs(graph, new Random(SEED));
        Bfs bfs = new Bfs();
        Dijkstra dijkstra = new Dijkstra();
        AStar aStar = new AStar();

        Scenario withoutClosures = runScenario(graph, pairs,
                new SearchOptions(new BitSet(), DEFAULT_TRANSFER_PENALTY_SECONDS),
                heuristic, bfs, dijkstra, aStar);
        Scenario withClosures = runScenario(graph, pairs,
                new SearchOptions(datasetClosures(definition, graph), DEFAULT_TRANSFER_PENALTY_SECONDS),
                heuristic, bfs, dijkstra, aStar);
        long datasetClosed = definition.stations().stream().filter(Station::closedByDataset).count();

        String report = renderReport(graph, pairs.size(), datasetClosed,
                withoutClosures, withClosures);
        Path parent = output.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(output, report, StandardCharsets.UTF_8);
    }

    private static Scenario runScenario(Graph graph, List<Pair> pairs, SearchOptions options,
                                        HaversineHeuristic heuristic, Bfs bfs,
                                        Dijkstra dijkstra, AStar aStar) {
        warmUp(graph, options, heuristic, pairs, bfs, dijkstra, aStar);
        Metrics bfsMetrics = new Metrics();
        Metrics dijkstraMetrics = new Metrics();
        Metrics aStarMetrics = new Metrics();
        int noRouteCount = 0;
        for (Pair pair : pairs) {
            SearchResult bfsResult = bfs.search(graph, pair.start(), pair.goal(), options);
            SearchResult dijkstraResult = dijkstra.search(graph, pair.start(), pair.goal(), options);
            SearchResult aStarResult = aStar.search(graph, pair.start(), pair.goal(), options, heuristic);
            if (dijkstraResult.found() != aStarResult.found()
                    || dijkstraResult.totalSeconds() != aStarResult.totalSeconds()
                    || dijkstraResult.found() != bfsResult.found()) {
                throw new IllegalStateException("Algorithm results disagree for pair "
                        + graph.idAt(pair.start()) + " -> " + graph.idAt(pair.goal()));
            }
            if (!bfsResult.found()) {
                noRouteCount++;
            } else {
                bfsMetrics.add(bfsResult);
                dijkstraMetrics.add(dijkstraResult);
                aStarMetrics.add(aStarResult);
            }
        }
        return new Scenario(noRouteCount, bfsMetrics, dijkstraMetrics, aStarMetrics);
    }

    private static BitSet datasetClosures(NetworkDefinition definition, Graph graph) {
        BitSet blocked = new BitSet(graph.nodeCount());
        for (Station station : definition.stations()) {
            if (station.closedByDataset()) blocked.set(graph.indexOfId(station.id()).orElseThrow());
        }
        return blocked;
    }

    private static List<Pair> createPairs(Graph graph, Random random) {
        List<Pair> pairs = new ArrayList<>(PAIR_COUNT);
        for (int i = 0; i < PAIR_COUNT; i++) {
            int start = random.nextInt(graph.nodeCount());
            int goal;
            do goal = random.nextInt(graph.nodeCount()); while (goal == start);
            pairs.add(new Pair(start, goal));
        }
        return List.copyOf(pairs);
    }

    private static void warmUp(Graph graph, SearchOptions options, HaversineHeuristic heuristic,
                               List<Pair> pairs, Bfs bfs, Dijkstra dijkstra, AStar aStar) {
        for (int round = 0; round < WARMUP_ROUNDS; round++) {
            for (int i = 0; i < WARMUP_PAIR_COUNT; i++) {
                Pair pair = pairs.get(i);
                bfs.search(graph, pair.start(), pair.goal(), options);
                dijkstra.search(graph, pair.start(), pair.goal(), options);
                aStar.search(graph, pair.start(), pair.goal(), options, heuristic);
            }
        }
    }

    private static String renderReport(Graph graph, int pairCount, long datasetClosedCount,
                                       Scenario withoutClosures, Scenario withClosures) {
        return "# Random-pair algorithm comparison\n\n"
                + "Generated by `NetworkImporterCli compare-random`; do not edit these measurements by hand.\n\n"
                + "- Random seed: `" + SEED + "`\n"
                + "- Station pairs: " + pairCount + " distinct-origin/destination queries\n"
                + "- Network: " + graph.nodeCount() + " stations from the repository dataset\n"
                + "- Transfer penalty: " + DEFAULT_TRANSFER_PENALTY_SECONDS + " seconds\n"
                + "- JIT warm-up: " + WARMUP_ROUNDS + " rounds over the first " + WARMUP_PAIR_COUNT
                + " pairs per scenario\n\n"
                + scenarioSection("Without station closures", withoutClosures, pairCount)
                + "\n"
                + scenarioSection("With dataset closures (" + datasetClosedCount
                + " stations blocked)", withClosures, pairCount)
                + "\nTimes are measured on the machine running the CLI and can vary between runs;"
                + " the seed fixes the query pairs. Averages only include pairs with a route;"
                + " pairs without one are reported separately.\n";
    }

    private static String scenarioSection(String title, Scenario scenario, int pairCount) {
        int foundCount = pairCount - scenario.noRouteCount();
        double noRoutePercent = scenario.noRouteCount() * 100.0 / pairCount;
        return "## " + title + "\n\n"
                + "- Pairs without a route: " + scenario.noRouteCount() + "/" + pairCount + " ("
                + String.format(Locale.ROOT, "%.1f", noRoutePercent) + "%)\n"
                + "- Averages cover the " + foundCount + " pairs with a route.\n\n"
                + "| Algorithm | Average expanded stations | Average time (µs) |\n"
                + "|---|---:|---:|\n"
                + (foundCount == 0 ? ""
                : metricRow("BFS", scenario.bfs(), foundCount)
                + metricRow("Dijkstra", scenario.dijkstra(), foundCount)
                + metricRow("A*", scenario.aStar(), foundCount));
    }

    private static String metricRow(String name, Metrics metrics, int queryCount) {
        return "| " + name + " | " + String.format(Locale.ROOT, "%.2f", metrics.expanded / (double) queryCount)
                + " | " + String.format(Locale.ROOT, "%.2f", metrics.nanos / (double) queryCount / 1_000.0)
                + " |\n";
    }

    private record Pair(int start, int goal) { }

    private record Scenario(int noRouteCount, Metrics bfs, Metrics dijkstra, Metrics aStar) { }

    private static final class Metrics {
        private long expanded;
        private long nanos;

        private void add(SearchResult result) {
            expanded += result.expanded().length;
            nanos += result.computeNanos();
        }
    }
}
