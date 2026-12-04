package com.troncalpathfinder.importer;

import static com.troncalpathfinder.importer.NetworkDefinition.RideConnection;
import static com.troncalpathfinder.importer.NetworkDefinition.Station;
import static com.troncalpathfinder.importer.NetworkDefinition.TransferConnection;
import static com.troncalpathfinder.importer.NetworkImporter.haversineMeters;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class NetworkLinkManager {
    private static final double CANDIDATE_RADIUS_METERS = 650;
    private static final List<String> LINK_HEADER = List.of("from_station", "to_station", "kind", "note");

    private NetworkLinkManager() {
    }

    public static NetworkDefinition apply(Path linksCsv, NetworkDefinition network) throws IOException {
        List<List<String>> rows = CsvReader.parse(Files.readString(linksCsv, StandardCharsets.UTF_8));
        if (rows.isEmpty() || !rows.getFirst().stream().map(String::trim).toList().equals(LINK_HEADER)) {
            throw invalid("network_links.csv must have header: " + String.join(",", LINK_HEADER));
        }

        Map<Integer, Station> stations = new HashMap<>();
        for (Station station : network.stations()) {
            stations.put(station.id(), station);
        }
        Set<Long> pairs = new HashSet<>();
        for (RideConnection ride : network.rides()) {
            pairs.add(pairKey(ride.fromStationId(), ride.toStationId()));
        }
        for (TransferConnection transfer : network.transfers()) {
            pairs.add(pairKey(transfer.fromStationId(), transfer.toStationId()));
        }
        List<RideConnection> rides = new ArrayList<>(network.rides());
        List<TransferConnection> transfers = new ArrayList<>(network.transfers());

        for (int rowIndex = 1; rowIndex < rows.size(); rowIndex++) {
            List<String> row = rows.get(rowIndex);
            int csvRow = rowIndex + 1;
            if (row.size() != LINK_HEADER.size()) {
                throw invalid("network_links.csv row " + csvRow + " must contain four columns");
            }
            int fromId = parseStationId(row.get(0), csvRow);
            int toId = parseStationId(row.get(1), csvRow);
            if (fromId >= toId) {
                throw invalid("network_links.csv row " + csvRow + " must store from_station < to_station");
            }
            Station from = stations.get(fromId);
            Station to = stations.get(toId);
            if (from == null || to == null) {
                throw invalid("network_links.csv row " + csvRow + " references unknown station "
                        + (from == null ? fromId : toId));
            }
            long pair = pairKey(fromId, toId);
            if (!pairs.add(pair)) {
                throw invalid("Duplicate connection between stations " + fromId + " and " + toId);
            }
            int distanceMeters = (int) Math.round(haversineMeters(
                    from.latitude(), from.longitude(), to.latitude(), to.longitude()));
            if (distanceMeters <= 0) {
                throw invalid("network_links.csv row " + csvRow + " has zero haversine distance");
            }

            switch (row.get(2).trim()) {
                case "continuation" -> {
                    if (from.traceId().equals(to.traceId())) {
                        throw invalid("Continuation between stations " + fromId + " and " + toId
                                + " must join different trazados");
                    }
                    rides.add(new RideConnection(fromId, toId, from.trunkLetter(), distanceMeters));
                }
                case "transfer" -> {
                    if (from.traceId().equals(to.traceId())) {
                        throw invalid("Transfer between stations " + fromId + " and " + toId
                                + " must join different trazados");
                    }
                    transfers.add(new TransferConnection(fromId, toId, distanceMeters));
                }
                default -> throw invalid("network_links.csv row " + csvRow
                        + " has unsupported kind: " + row.get(2));
            }
        }

        rides.sort(Comparator.comparingInt(RideConnection::fromStationId)
                .thenComparingInt(RideConnection::toStationId));
        transfers.sort(Comparator.comparingInt(TransferConnection::fromStationId)
                .thenComparingInt(TransferConnection::toStationId));
        NetworkDefinition linkedNetwork = new NetworkDefinition(
                network.stations(), network.trunks(), rides, transfers);
        validateConnected(linkedNetwork);
        return linkedNetwork;
    }

    public static void validateConnected(NetworkDefinition network) throws IOException {
        if (network.stations().isEmpty()) {
            throw invalid("Network contains no stations");
        }
        Map<Integer, List<Integer>> adjacency = new HashMap<>();
        for (Station station : network.stations()) {
            adjacency.put(station.id(), new ArrayList<>());
        }
        for (RideConnection ride : network.rides()) {
            connect(adjacency, ride.fromStationId(), ride.toStationId());
        }
        for (TransferConnection transfer : network.transfers()) {
            connect(adjacency, transfer.fromStationId(), transfer.toStationId());
        }

        Map<Integer, Station> stations = new HashMap<>();
        network.stations().forEach(station -> stations.put(station.id(), station));
        Set<Integer> visited = new HashSet<>();
        List<List<Integer>> components = new ArrayList<>();
        for (Station station : network.stations().stream()
                .sorted(Comparator.comparingInt(Station::id))
                .toList()) {
            if (!visited.add(station.id())) {
                continue;
            }
            List<Integer> component = new ArrayList<>();
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(station.id());
            while (!queue.isEmpty()) {
                int current = queue.removeFirst();
                component.add(current);
                for (int neighbor : adjacency.get(current)) {
                    if (visited.add(neighbor)) {
                        queue.addLast(neighbor);
                    }
                }
            }
            component.sort(Integer::compareTo);
            components.add(component);
        }
        if (components.size() > 1) {
            String description = components.stream()
                    .map(component -> component.stream()
                            .map(id -> id + " (" + stations.get(id).name() + ")")
                            .toList()
                            .toString())
                    .reduce((first, second) -> first + "; " + second)
                    .orElse("");
            throw invalid("Network has " + components.size()
                    + " disconnected components (dataset closures are ignored): " + description);
        }
    }

    public static int writeCandidates(
            Path output,
            NetworkDefinition network,
            List<TraceEndpoints> traceEndpoints) throws IOException {
        Map<String, List<Set<Integer>>> endpointStations = findEndpointStations(network, traceEndpoints);
        Map<Long, CandidateBuilder> candidates = new TreeMap<>();

        List<Station> stations = network.stations();
        for (int firstIndex = 0; firstIndex < stations.size(); firstIndex++) {
            Station first = stations.get(firstIndex);
            for (int secondIndex = firstIndex + 1; secondIndex < stations.size(); secondIndex++) {
                Station second = stations.get(secondIndex);
                if (first.traceId().equals(second.traceId())) {
                    continue;
                }
                double distance = haversineMeters(
                        first.latitude(), first.longitude(), second.latitude(), second.longitude());
                if (distance <= CANDIDATE_RADIUS_METERS) {
                    builder(candidates, first, second, distance).reasons().add("within_650m");
                }
            }
        }

        List<TraceEndpoints> traces = traceEndpoints.stream()
                .sorted(Comparator.comparing(TraceEndpoints::traceId))
                .toList();
        for (int firstIndex = 0; firstIndex < traces.size(); firstIndex++) {
            TraceEndpoints firstTrace = traces.get(firstIndex);
            for (int secondIndex = firstIndex + 1; secondIndex < traces.size(); secondIndex++) {
                TraceEndpoints secondTrace = traces.get(secondIndex);
                Set<String> sharedNames = sharedTerminalNames(firstTrace, secondTrace);
                if (sharedNames.isEmpty()) {
                    continue;
                }
                List<EndpointPair> endpointPairs = new ArrayList<>();
                List<Set<Integer>> firstEnds = endpointStations.getOrDefault(firstTrace.traceId(), List.of());
                List<Set<Integer>> secondEnds = endpointStations.getOrDefault(secondTrace.traceId(), List.of());
                if (firstEnds.isEmpty() || secondEnds.isEmpty()) {
                    continue;
                }
                for (Set<Integer> firstEnd : firstEnds) {
                    for (Set<Integer> secondEnd : secondEnds) {
                        for (int firstId : firstEnd) {
                            for (int secondId : secondEnd) {
                                Station first = stationById(stations, firstId);
                                Station second = stationById(stations, secondId);
                                double distance = haversineMeters(
                                        first.latitude(), first.longitude(), second.latitude(), second.longitude());
                                endpointPairs.add(new EndpointPair(first, second, distance));
                            }
                        }
                    }
                }
                double nearestDistance = endpointPairs.stream()
                        .mapToDouble(EndpointPair::distanceMeters)
                        .min()
                        .orElseThrow();
                for (EndpointPair endpointPair : endpointPairs) {
                    if (endpointPair.distanceMeters() > nearestDistance + 1) {
                        continue;
                    }
                    CandidateBuilder candidate = builder(
                            candidates,
                            endpointPair.first(),
                            endpointPair.second(),
                            endpointPair.distanceMeters());
                    for (String sharedName : sharedNames) {
                        candidate.reasons().add("shared_endpoint:" + sharedName);
                    }
                }
            }
        }

        StringBuilder csv = new StringBuilder(
                "from_station,to_station,distance_m,from_name,from_trace,to_name,to_trace,reason\n");
        for (CandidateBuilder candidate : candidates.values()) {
            csv.append(csvRow(List.of(
                    Integer.toString(candidate.from().id()),
                    Integer.toString(candidate.to().id()),
                    Long.toString(Math.round(candidate.distanceMeters())),
                    candidate.from().name(),
                    candidate.from().traceId(),
                    candidate.to().name(),
                    candidate.to().traceId(),
                    String.join(";", candidate.reasons()))));
        }
        Files.writeString(output, csv, StandardCharsets.UTF_8);
        return candidates.size();
    }

    private static Map<String, List<Set<Integer>>> findEndpointStations(
            NetworkDefinition network,
            List<TraceEndpoints> traceEndpoints) {
        Map<String, List<Station>> stationsByTrace = new HashMap<>();
        for (Station station : network.stations()) {
            stationsByTrace.computeIfAbsent(station.traceId(), ignored -> new ArrayList<>()).add(station);
        }
        Map<String, List<Set<Integer>>> result = new HashMap<>();
        for (TraceEndpoints trace : traceEndpoints) {
            List<Station> stations = stationsByTrace.getOrDefault(trace.traceId(), List.of());
            if (stations.isEmpty()) {
                continue;
            }
            List<Set<Integer>> endpointIds = List.of(
                    nearestStationIds(stations, trace.firstLatitude(), trace.firstLongitude()),
                    nearestStationIds(stations, trace.lastLatitude(), trace.lastLongitude()));
            result.put(trace.traceId(), endpointIds);
        }
        return result;
    }

    private static Set<Integer> nearestStationIds(
            List<Station> stations,
            double latitude,
            double longitude) {
        double nearestDistance = stations.stream()
                .mapToDouble(station -> haversineMeters(
                        station.latitude(), station.longitude(), latitude, longitude))
                .min()
                .orElseThrow();
        Set<Integer> destination = new LinkedHashSet<>();
        for (Station station : stations) {
            double stationDistance = haversineMeters(
                    station.latitude(), station.longitude(), latitude, longitude);
            if (stationDistance <= nearestDistance + 1) {
                destination.add(station.id());
            }
        }
        return destination;
    }

    private static Station stationById(List<Station> stations, int id) {
        return stations.stream().filter(station -> station.id() == id).findFirst().orElseThrow();
    }

    private static Set<String> sharedTerminalNames(TraceEndpoints first, TraceEndpoints second) {
        Set<String> names = new HashSet<>();
        addSharedTerminalName(names, first.finalName(), second.originName());
        addSharedTerminalName(names, second.finalName(), first.originName());
        return names;
    }

    private static void addSharedTerminalName(Set<String> names, String first, String second) {
        String normalizedFirst = NetworkImporter.normalizeName(first);
        String normalizedSecond = NetworkImporter.normalizeName(second);
        if (!normalizedFirst.isEmpty() && normalizedFirst.equals(normalizedSecond)) {
            names.add(normalizedFirst);
        }
    }

    private static CandidateBuilder builder(
            Map<Long, CandidateBuilder> candidates,
            Station first,
            Station second,
            double distance) {
        Station from = first.id() < second.id() ? first : second;
        Station to = first.id() < second.id() ? second : first;
        long key = pairKey(from.id(), to.id());
        return candidates.computeIfAbsent(key, ignored -> new CandidateBuilder(from, to, distance));
    }

    private static String csvRow(List<String> fields) {
        return fields.stream()
                .map(value -> "\"" + value.replace("\"", "\"\"") + "\"")
                .reduce((first, second) -> first + "," + second)
                .orElse("")
                + "\n";
    }

    private static void connect(Map<Integer, List<Integer>> adjacency, int first, int second) throws IOException {
        List<Integer> firstNeighbors = adjacency.get(first);
        List<Integer> secondNeighbors = adjacency.get(second);
        if (firstNeighbors == null || secondNeighbors == null) {
            throw invalid("Connection references a station not present in the network");
        }
        firstNeighbors.add(second);
        secondNeighbors.add(first);
    }

    private static int parseStationId(String value, int rowNumber) throws IOException {
        try {
            int id = Integer.parseInt(value.trim());
            if (id <= 0) {
                throw new NumberFormatException("not positive");
            }
            return id;
        } catch (NumberFormatException exception) {
            throw invalid("Invalid station id in network_links.csv row " + rowNumber);
        }
    }

    private static long pairKey(int fromId, int toId) {
        return ((long) fromId << 32) | (toId & 0xFFFF_FFFFL);
    }

    private static IOException invalid(String message) {
        return new IOException("Invalid network links: " + message);
    }

    public record TraceEndpoints(
            String traceId,
            String originName,
            String finalName,
            double firstLatitude,
            double firstLongitude,
            double lastLatitude,
            double lastLongitude) {
    }

    private record EndpointPair(Station first, Station second, double distanceMeters) {
    }

    private static final class CandidateBuilder {
        private final Station from;
        private final Station to;
        private final double distanceMeters;
        private final Set<String> reasons = new LinkedHashSet<>();

        private CandidateBuilder(Station from, Station to, double distanceMeters) {
            this.from = from;
            this.to = to;
            this.distanceMeters = distanceMeters;
        }

        private Station from() {
            return from;
        }

        private Station to() {
            return to;
        }

        private double distanceMeters() {
            return distanceMeters;
        }

        private Set<String> reasons() {
            return reasons;
        }
    }
}
