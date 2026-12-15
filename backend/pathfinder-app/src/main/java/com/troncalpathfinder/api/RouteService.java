package com.troncalpathfinder.api;

import com.troncalpathfinder.core.AStar;
import com.troncalpathfinder.core.Bfs;
import com.troncalpathfinder.core.Dijkstra;
import com.troncalpathfinder.core.EdgeKind;
import com.troncalpathfinder.core.Graph;
import com.troncalpathfinder.core.SearchOptions;
import com.troncalpathfinder.core.SearchResult;
import com.troncalpathfinder.core.SearchStatus;
import com.troncalpathfinder.graphload.HaversineHeuristic;
import com.troncalpathfinder.graphload.NetworkGraphProvider;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public final class RouteService {
    private static final System.Logger LOGGER = System.getLogger(RouteService.class.getName());
    private static final int DEFAULT_TRANSFER_PENALTY_SECONDS = 300;
    private static final int COMPUTE_SAMPLES = 5;

    private final JdbcClient jdbc;
    private final NetworkGraphProvider graphProvider;
    private final double rideSpeedKmh;
    private final Bfs bfs = new Bfs();
    private final Dijkstra dijkstra = new Dijkstra();
    private final AStar aStar = new AStar();

    public RouteService(JdbcClient jdbc, NetworkGraphProvider graphProvider,
                        @Value("${pathfinder.graph.ride-speed-kmh:25}") double rideSpeedKmh) {
        this.jdbc = jdbc;
        this.graphProvider = graphProvider;
        this.rideSpeedKmh = rideSpeedKmh;
    }

    public RouteResponse route(RouteRequest request) {
        if (request == null) throw new InvalidRequestException("Request body is required");
        Graph graph = graphProvider.getGraph();
        Query query = validateAndBuild(request.originId(), request.destinationId(),
                request.closedStationIds(), request.transferPenaltySeconds(), graph);
        Algorithm algorithm;
        try {
            algorithm = Algorithm.valueOf(request.algorithm());
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new InvalidRequestException("algorithm must be BFS, DIJKSTRA, or ASTAR");
        }
        SearchResult result = medianSearch(() -> search(graph, query, algorithm));
        return toResponse(graph, result, algorithm.name(), query.options().blocked());
    }

    public CompareResponse compare(RouteController.CompareRequest request) {
        if (request == null) throw new InvalidRequestException("Request body is required");
        Graph graph = graphProvider.getGraph();
        Query query = validateAndBuild(request.originId(), request.destinationId(),
                request.closedStationIds(), request.transferPenaltySeconds(), graph);
        SearchResult bfsResult = medianSearch(
                () -> bfs.search(graph, query.originIndex(), query.destinationIndex(), query.options()));
        SearchResult dijkstraResult = medianSearch(
                () -> dijkstra.search(graph, query.originIndex(), query.destinationIndex(), query.options()));
        SearchResult aStarResult = medianSearch(() -> aStar.search(graph, query.originIndex(), query.destinationIndex(), query.options(),
                new HaversineHeuristic(graph, rideSpeedKmh)));

        if (dijkstraResult.found() != aStarResult.found()
                || (dijkstraResult.found() && dijkstraResult.totalSeconds() != aStarResult.totalSeconds())) {
            LOGGER.log(System.Logger.Level.ERROR,
                    "Route algorithm invariant failed: Dijkstra status/cost={0}/{1}, A* status/cost={2}/{3}",
                    dijkstraResult.status(), dijkstraResult.totalSeconds(),
                    aStarResult.status(), aStarResult.totalSeconds());
            throw new AlgorithmMismatchException();
        }

        List<RouteResponse> results = List.of(
                toResponse(graph, bfsResult, Algorithm.BFS.name(), query.options().blocked()),
                toResponse(graph, dijkstraResult, Algorithm.DIJKSTRA.name(), query.options().blocked()),
                toResponse(graph, aStarResult, Algorithm.ASTAR.name(), query.options().blocked()));
        String note = "NOT_APPLICABLE";
        if (bfsResult.status() == SearchStatus.FOUND && dijkstraResult.status() == SearchStatus.FOUND) {
            note = bfsResult.totalSeconds() > dijkstraResult.totalSeconds() ? "BFS_DIFFERS" : "SAME_COST";
        }
        return new CompareResponse(results, note);
    }

    private SearchResult search(Graph graph, Query query, Algorithm algorithm) {
        return switch (algorithm) {
            case BFS -> bfs.search(graph, query.originIndex(), query.destinationIndex(), query.options());
            case DIJKSTRA -> dijkstra.search(graph, query.originIndex(), query.destinationIndex(), query.options());
            case ASTAR -> aStar.search(graph, query.originIndex(), query.destinationIndex(), query.options(),
                    new HaversineHeuristic(graph, rideSpeedKmh));
        };
    }

    private SearchResult medianSearch(SearchOperation operation) {
        SearchResult representative = null;
        long[] samples = new long[COMPUTE_SAMPLES];
        for (int i = 0; i < COMPUTE_SAMPLES; i++) {
            representative = operation.run();
            samples[i] = representative.computeNanos();
        }
        Arrays.sort(samples);
        return new SearchResult(representative.status(), representative.path(), representative.totalSeconds(),
                representative.expanded(), samples[COMPUTE_SAMPLES / 2]);
    }

    private Query validateAndBuild(Integer originId, Integer destinationId, List<Integer> closedStationIds,
                                   Integer transferPenaltySeconds, Graph graph) {
        if (originId == null || destinationId == null) {
            throw new InvalidRequestException("originId and destinationId are required");
        }
        int penalty = transferPenaltySeconds == null ? DEFAULT_TRANSFER_PENALTY_SECONDS : transferPenaltySeconds;
        if (penalty < 0 || penalty > 1800) {
            throw new InvalidRequestException("transferPenaltySeconds must be between 0 and 1800");
        }
        int origin = findStation(graph, originId);
        int destination = findStation(graph, destinationId);
        BitSet blocked = new BitSet(graph.nodeCount());
        if (closedStationIds != null) {
            for (Integer stationId : closedStationIds) {
                if (stationId == null) throw new InvalidRequestException("closedStationIds cannot contain null");
                blocked.set(findStation(graph, stationId));
            }
        }
        return new Query(origin, destination, new SearchOptions(blocked, penalty));
    }

    private int findStation(Graph graph, int stationId) {
        return graph.indexOfId(stationId).orElseThrow(() -> new StationNotFoundException(stationId));
    }

    private RouteResponse toResponse(Graph graph, SearchResult result, String algorithm, BitSet blockedNodes) {
        int[] path = result.path();
        int[] expanded = result.expanded();
        Set<Integer> closedStationIds = new HashSet<>();
        blockedNodes.stream().forEach(node -> closedStationIds.add(graph.idAt(node)));
        List<Integer> pathIds = new ArrayList<>(path.length);
        for (int node : path) pathIds.add(graph.idAt(node));
        Map<Integer, StationDetails> stations = stationDetails(pathIds);
        Map<Long, EdgeDetails> edges = edgeDetails(path, graph);
        List<PathStep> steps = new ArrayList<>(path.length);
        int stops = 0;
        int transfers = 0;
        for (int i = 0; i < path.length; i++) {
            int node = path[i];
            String legToNext = null;
            String trunkLetter = null;
            if (i + 1 < path.length) {
                EdgeDetails edge = edges.get(edgeKey(graph.idAt(node), graph.idAt(path[i + 1])));
                if (edge == null) throw new IllegalStateException("A route contains a missing database edge");
                EdgeKind kind = edge.kind();
                legToNext = kind.name();
                if (kind == EdgeKind.RIDE) {
                    stops++;
                    trunkLetter = edge.trunkLetter();
                } else {
                    transfers++;
                }
            }
            StationDetails station = stations.get(graph.idAt(node));
            steps.add(new PathStep(station.id(), station.name(), station.lat(), station.lon(),
                    legToNext, trunkLetter, closedStationIds.contains(station.id())));
        }
        List<Integer> exploredIds = new ArrayList<>(expanded.length);
        for (int node : expanded) exploredIds.add(graph.idAt(node));
        String status = result.status() == SearchStatus.FOUND ? "OK" : result.status().name();
        return new RouteResponse(algorithm, status, result.totalSeconds(), stops, transfers,
                steps, exploredIds.size(), exploredIds, result.computeNanos() / 1000);
    }

    private Map<Integer, StationDetails> stationDetails(List<Integer> stationIds) {
        if (stationIds.isEmpty()) return Map.of();
        Map<Integer, StationDetails> details = new HashMap<>();
        jdbc.sql("SELECT id, name, lat, lon FROM station WHERE id IN (:ids)")
                .param("ids", stationIds)
                .query((rs, row) -> {
                    StationDetails station = new StationDetails(rs.getInt("id"), rs.getString("name"),
                            rs.getDouble("lat"), rs.getDouble("lon"));
                    details.put(station.id(), station);
                    return station.id();
                }).list();
        if (details.size() != stationIds.stream().distinct().count()) {
            throw new IllegalStateException("A route references a station missing from the database");
        }
        return details;
    }

    private Map<Long, EdgeDetails> edgeDetails(int[] path, Graph graph) {
        if (path.length < 2) return Map.of();
        List<Integer> ids = new ArrayList<>(path.length);
        for (int node : path) ids.add(graph.idAt(node));
        Map<Long, EdgeDetails> details = new HashMap<>();
        jdbc.sql("""
                        SELECT from_station, to_station, kind, trunk_letter FROM connection
                        WHERE from_station IN (:ids) AND to_station IN (:ids)
                        """)
                .param("ids", ids)
                .query((rs, row) -> {
                    int from = rs.getInt("from_station");
                    int to = rs.getInt("to_station");
                    EdgeKind kind = EdgeKind.valueOf(rs.getString("kind"));
                    String trunk = rs.getString("trunk_letter");
                    details.put(edgeKey(from, to), new EdgeDetails(kind, trunk == null ? null : trunk.trim()));
                    details.put(edgeKey(to, from), new EdgeDetails(kind, trunk == null ? null : trunk.trim()));
                    return from;
                }).list();
        return details;
    }

    private static long edgeKey(int from, int to) {
        return ((long) from << 32) | (to & 0xffffffffL);
    }

    private enum Algorithm { BFS, DIJKSTRA, ASTAR }
    @FunctionalInterface private interface SearchOperation { SearchResult run(); }
    private record Query(int originIndex, int destinationIndex, SearchOptions options) { }
    private record StationDetails(int id, String name, double lat, double lon) { }
    private record EdgeDetails(EdgeKind kind, String trunkLetter) { }
    public record RouteRequest(Integer originId, Integer destinationId, String algorithm,
                               List<Integer> closedStationIds, Integer transferPenaltySeconds) { }
    public record PathStep(int stationId, String name, double lat, double lon,
                           String legToNext, String trunkLetter, boolean noStop) { }
    public record RouteResponse(String algorithm, String status, int totalSeconds, int stops, int transfers,
                                List<PathStep> path, int exploredCount, List<Integer> explored,
                                long computeMicros) { }
    public record CompareResponse(List<RouteResponse> results, String note) { }
}
