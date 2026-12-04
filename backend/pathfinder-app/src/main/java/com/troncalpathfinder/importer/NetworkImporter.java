package com.troncalpathfinder.importer;

import static com.troncalpathfinder.importer.NetworkDefinition.RideConnection;
import static com.troncalpathfinder.importer.NetworkDefinition.Station;
import static com.troncalpathfinder.importer.NetworkDefinition.Trunk;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class NetworkImporter {
    private static final System.Logger LOGGER = System.getLogger(NetworkImporter.class.getName());
    private static final double PROJECTION_COS_LATITUDE = Math.cos(Math.toRadians(4.65));
    private static final double MAX_STATION_OFFSET_METERS = 400;
    private static final Set<String> DEFAULT_EXCLUDED_TRACES = Set.of("TZ022", "TZ022A");
    private static final Map<String, String> TRUNK_COLORS = Map.ofEntries(
            Map.entry("A", "#0072B2"),
            Map.entry("B", "#E69F00"),
            Map.entry("C", "#009E73"),
            Map.entry("D", "#D55E00"),
            Map.entry("E", "#CC79A7"),
            Map.entry("F", "#56B4E9"),
            Map.entry("G", "#F0E442"),
            Map.entry("H", "#332288"),
            Map.entry("J", "#44AA99"),
            Map.entry("K", "#117733"),
            Map.entry("L", "#AA4499"),
            Map.entry("M", "#999933"),
            Map.entry("Z", "#882255"));

    public NetworkDefinition importFiles(Path stationsCsv, Path tracesGeoJson) throws IOException {
        return importFiles(stationsCsv, tracesGeoJson, DEFAULT_EXCLUDED_TRACES);
    }

    public NetworkDefinition importFiles(
            Path stationsCsv,
            Path tracesGeoJson,
            Set<String> excludedTraces) throws IOException {
        Set<String> excluded = Set.copyOf(excludedTraces);
        Map<String, List<RawStation>> stationsByTrace = readStations(stationsCsv, excluded);
        Map<String, Trace> traces = readTraces(tracesGeoJson, excluded);
        Map<String, Trunk> trunksByLetter = new HashMap<>();
        Map<Integer, Station> importedStations = new HashMap<>();
        Map<String, List<ProjectedStation>> projectedByTrace = new HashMap<>();

        for (String traceId : stationsByTrace.keySet().stream().sorted().toList()) {
            Trace trace = traces.get(traceId);
            if (trace == null) {
                throw invalid("No type-1 trace found for station trace " + traceId);
            }
            List<RawStation> traceStations = stationsByTrace.get(traceId);
            Trunk trunk = new Trunk(
                    trace.trunkLetter(),
                    trace.trunkName(),
                    TRUNK_COLORS.get(trace.trunkLetter()));
            Trunk previousTrunk = trunksByLetter.putIfAbsent(trunk.letter(), trunk);
            if (previousTrunk != null && !previousTrunk.name().equals(trunk.name())) {
                throw invalid("Trunk " + trunk.letter() + " has conflicting names");
            }

            for (RawStation rawStation : traceStations) {
                Projection projection = projectOnto(rawStation, trace.points());
                if (projection.distanceMeters() > MAX_STATION_OFFSET_METERS) {
                    throw invalid(String.format(
                            Locale.ROOT,
                            "Station %d (%s) is %.1f m from trace %s; maximum is %.0f m",
                            rawStation.id(),
                            rawStation.name(),
                            projection.distanceMeters(),
                            rawStation.traceId(),
                            MAX_STATION_OFFSET_METERS));
                }
                Station station = new Station(
                        rawStation.id(),
                        rawStation.name(),
                        normalizeName(rawStation.name()),
                        rawStation.latitude(),
                        rawStation.longitude(),
                        trace.trunkLetter(),
                        rawStation.traceId(),
                        rawStation.operatingStage());
                importedStations.put(station.id(), station);
                projectedByTrace.computeIfAbsent(rawStation.traceId(), ignored -> new ArrayList<>())
                        .add(new ProjectedStation(rawStation, projection.arcMeters()));
            }
        }

        List<RideConnection> rides = buildRides(projectedByTrace, traces);
        List<Station> stations = importedStations.values().stream()
                .sorted(Comparator.comparingInt(Station::id))
                .toList();
        List<Trunk> trunks = trunksByLetter.values().stream()
                .sorted(Comparator.comparing(Trunk::letter))
                .toList();
        return new NetworkDefinition(stations, trunks, rides);
    }

    static String normalizeName(String name) {
        String decomposed = Normalizer.normalize(name, Normalizer.Form.NFD).toLowerCase(Locale.ROOT);
        StringBuilder normalized = new StringBuilder(decomposed.length());
        boolean pendingSpace = false;
        for (int i = 0; i < decomposed.length(); i++) {
            char current = decomposed.charAt(i);
            int type = Character.getType(current);
            if (type == Character.NON_SPACING_MARK
                    || type == Character.COMBINING_SPACING_MARK
                    || type == Character.ENCLOSING_MARK) {
                continue;
            }
            if (current >= 'a' && current <= 'z' || current >= '0' && current <= '9') {
                if (pendingSpace && !normalized.isEmpty()) {
                    normalized.append(' ');
                }
                normalized.append(current);
                pendingSpace = false;
            } else {
                pendingSpace = true;
            }
        }
        return normalized.toString();
    }

    private static Map<String, List<RawStation>> readStations(Path path, Set<String> excluded) throws IOException {
        List<List<String>> rows = CsvReader.parse(Files.readString(path, StandardCharsets.UTF_8));
        if (rows.isEmpty()) {
            throw invalid("Station CSV is empty");
        }
        Map<String, Integer> columns = new LinkedHashMap<>();
        List<String> header = rows.getFirst();
        for (int i = 0; i < header.size(); i++) {
            String name = header.get(i).trim();
            if (columns.putIfAbsent(name, i) != null) {
                throw invalid("Duplicate station CSV column: " + name);
            }
        }
        for (String required : List.of(
                "num_est", "nom_est", "latitud", "longitud", "id_trazado", "eta_oper", "esta_oper")) {
            if (!columns.containsKey(required)) {
                throw invalid("Station CSV is missing required column: " + required);
            }
        }

        Set<Integer> ids = new HashSet<>();
        Map<String, List<RawStation>> byTrace = new HashMap<>();
        for (int rowIndex = 1; rowIndex < rows.size(); rowIndex++) {
            List<String> row = rows.get(rowIndex);
            if (row.size() != header.size()) {
                throw invalid("Station CSV row " + (rowIndex + 1) + " has an unexpected number of columns");
            }

            int id = parseInt(value(row, columns, "num_est"), "num_est", rowIndex + 1);
            if (!ids.add(id)) {
                throw invalid("Duplicate station num_est: " + id);
            }
            String name = value(row, columns, "nom_est").trim();
            if (name.isEmpty()) {
                throw invalid("Station " + id + " has an empty name");
            }
            double latitude = parseDouble(value(row, columns, "latitud"), "latitud", rowIndex + 1);
            double longitude = parseDouble(value(row, columns, "longitud"), "longitud", rowIndex + 1);
            if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
                throw invalid("Station " + id + " has coordinates outside WGS84 bounds");
            }
            String traceId = value(row, columns, "id_trazado").trim();
            if (traceId.isEmpty()) {
                throw invalid("Station " + id + " has an empty id_trazado");
            }
            int existingCode = parseInt(value(row, columns, "esta_oper"), "esta_oper", rowIndex + 1);
            if (existingCode != 1) {
                throw invalid("Station " + id + " is not existing infrastructure (esta_oper=" + existingCode + ")");
            }
            int operatingStage = parseInt(value(row, columns, "eta_oper"), "eta_oper", rowIndex + 1);
            if (operatingStage < 1 || operatingStage > 4) {
                throw invalid("Station " + id + " has unsupported eta_oper code " + operatingStage);
            }
            if (!excluded.contains(traceId)) {
                byTrace.computeIfAbsent(traceId, ignored -> new ArrayList<>())
                        .add(new RawStation(id, name, latitude, longitude, traceId, operatingStage));
            }
        }
        return byTrace;
    }

    private static Map<String, Trace> readTraces(Path path, Set<String> excluded) throws IOException {
        Object parsed = JsonParser.parse(Files.readString(path, StandardCharsets.UTF_8));
        Map<?, ?> collection = object(parsed, "GeoJSON root");
        if (!"FeatureCollection".equals(string(collection.get("type"), "GeoJSON type"))) {
            throw invalid("GeoJSON root must be a FeatureCollection");
        }
        List<?> features = array(collection.get("features"), "GeoJSON features");
        Map<String, Trace> traces = new HashMap<>();
        for (int index = 0; index < features.size(); index++) {
            Map<?, ?> feature = object(features.get(index), "feature " + index);
            Map<?, ?> properties = object(feature.get("properties"), "feature properties");
            int type = integer(properties.get("tipo_tra"), "tipo_tra in feature " + index);
            if (type == 2) {
                continue;
            }
            if (type != 1) {
                throw invalid("Unsupported tipo_tra " + type + " in feature " + index);
            }
            String id = string(properties.get("id_trazado"), "id_trazado in feature " + index);
            if (excluded.contains(id)) {
                continue;
            }
            String letter = string(properties.get("le_troncal"), "le_troncal in feature " + index);
            String trunkName = string(properties.get("nom_tronc"), "nom_tronc in feature " + index);
            if (letter.length() != 1 || !TRUNK_COLORS.containsKey(letter)) {
                throw invalid("No configured trunk color for le_troncal " + letter);
            }
            List<List<Point>> parts = readGeometry(feature.get("geometry"), index);
            List<Point> line = stitch(parts, id);
            Trace trace = new Trace(id, letter, trunkName, line);
            if (traces.putIfAbsent(id, trace) != null) {
                throw invalid("Duplicate type-1 trace feature: " + id);
            }
        }
        return traces;
    }

    private static List<List<Point>> readGeometry(Object geometryValue, int featureIndex) throws IOException {
        Map<?, ?> geometry = object(geometryValue, "geometry in feature " + featureIndex);
        String type = string(geometry.get("type"), "geometry type in feature " + featureIndex);
        Object coordinates = geometry.get("coordinates");
        List<List<Point>> parts = new ArrayList<>();
        if ("LineString".equals(type)) {
            parts.add(readLine(coordinates, featureIndex));
        } else if ("MultiLineString".equals(type)) {
            List<?> lines = array(coordinates, "MultiLineString coordinates in feature " + featureIndex);
            for (Object line : lines) {
                parts.add(readLine(line, featureIndex));
            }
        } else {
            throw invalid("Unsupported geometry type " + type + " in feature " + featureIndex);
        }
        if (parts.isEmpty()) {
            throw invalid("Geometry has no line parts in feature " + featureIndex);
        }
        return parts;
    }

    private static List<Point> readLine(Object coordinates, int featureIndex) throws IOException {
        List<?> positions = array(coordinates, "line coordinates in feature " + featureIndex);
        if (positions.size() < 2) {
            throw invalid("Line in feature " + featureIndex + " must contain at least two positions");
        }
        List<Point> points = new ArrayList<>(positions.size());
        for (Object positionValue : positions) {
            List<?> position = array(positionValue, "coordinate position in feature " + featureIndex);
            if (position.size() < 2) {
                throw invalid("Coordinate position in feature " + featureIndex + " needs longitude and latitude");
            }
            double longitude = number(position.getFirst(), "longitude in feature " + featureIndex);
            double latitude = number(position.get(1), "latitude in feature " + featureIndex);
            if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
                throw invalid("Coordinate in feature " + featureIndex + " is outside WGS84 bounds");
            }
            points.add(project(longitude, latitude));
        }
        return List.copyOf(points);
    }

    private static List<Point> stitch(List<List<Point>> parts, String traceId) throws IOException {
        int longestIndex = 0;
        double longestLength = -1;
        for (int i = 0; i < parts.size(); i++) {
            double length = lineLength(parts.get(i));
            if (length > longestLength) {
                longestLength = length;
                longestIndex = i;
            }
        }
        if (longestLength <= 0) {
            throw invalid("Trace " + traceId + " has no positive-length geometry");
        }

        List<Point> chain = new ArrayList<>(parts.get(longestIndex));
        Set<Integer> used = new HashSet<>();
        used.add(longestIndex);
        while (used.size() < parts.size()) {
            Attachment best = null;
            for (int index = 0; index < parts.size(); index++) {
                if (used.contains(index)) {
                    continue;
                }
                for (int side = 0; side < 2; side++) {
                    for (int reverse = 0; reverse < 2; reverse++) {
                        boolean reversed = reverse == 1;
                        List<Point> part = parts.get(index);
                        Point endpoint = side == 0
                                ? reversed ? part.getFirst() : part.getLast()
                                : reversed ? part.getLast() : part.getFirst();
                        Point chainEndpoint = side == 0 ? chain.getFirst() : chain.getLast();
                        Attachment candidate = new Attachment(
                                index,
                                side,
                                reversed,
                                distance(endpoint, chainEndpoint));
                        if (isBetter(candidate, best)) {
                            best = candidate;
                        }
                    }
                }
            }
            if (best == null) {
                throw invalid("Could not stitch geometry parts for trace " + traceId);
            }
            List<Point> selected = parts.get(best.partIndex());
            List<Point> oriented = best.reversed() ? reversed(selected) : selected;
            List<Point> joined = new ArrayList<>(chain.size() + oriented.size());
            if (best.side() == 0) {
                joined.addAll(oriented);
                appendSkippingDuplicate(joined, chain);
            } else {
                joined.addAll(chain);
                appendSkippingDuplicate(joined, oriented);
            }
            chain = joined;
            used.add(best.partIndex());
        }
        return List.copyOf(chain);
    }

    private static boolean isBetter(Attachment candidate, Attachment current) {
        if (current == null || candidate.gapMeters() < current.gapMeters() - 1e-9) {
            return true;
        }
        if (Math.abs(candidate.gapMeters() - current.gapMeters()) > 1e-9) {
            return false;
        }
        if (candidate.partIndex() != current.partIndex()) {
            return candidate.partIndex() < current.partIndex();
        }
        if (candidate.side() != current.side()) {
            return candidate.side() < current.side();
        }
        return !candidate.reversed() && current.reversed();
    }

    private static List<Point> reversed(List<Point> points) {
        List<Point> result = new ArrayList<>(points);
        java.util.Collections.reverse(result);
        return result;
    }

    private static void appendSkippingDuplicate(List<Point> destination, List<Point> points) {
        int start = !destination.isEmpty()
                && distance(destination.getLast(), points.getFirst()) <= 1e-6
                ? 1
                : 0;
        destination.addAll(points.subList(start, points.size()));
    }

    private static double lineLength(List<Point> points) {
        double length = 0;
        for (int i = 1; i < points.size(); i++) {
            length += distance(points.get(i - 1), points.get(i));
        }
        return length;
    }

    private static Projection projectOnto(RawStation station, List<Point> line) throws IOException {
        Point source = project(station.longitude(), station.latitude());
        double bestDistance = Double.POSITIVE_INFINITY;
        double bestArc = 0;
        double arcBeforeSegment = 0;
        for (int i = 1; i < line.size(); i++) {
            Point start = line.get(i - 1);
            Point end = line.get(i);
            double dx = end.x() - start.x();
            double dy = end.y() - start.y();
            double segmentLengthSquared = dx * dx + dy * dy;
            double segmentLength = Math.sqrt(segmentLengthSquared);
            if (segmentLength == 0) {
                continue;
            }
            double fraction = ((source.x() - start.x()) * dx + (source.y() - start.y()) * dy)
                    / segmentLengthSquared;
            fraction = Math.max(0, Math.min(1, fraction));
            double projectedX = start.x() + fraction * dx;
            double projectedY = start.y() + fraction * dy;
            double offset = Math.hypot(source.x() - projectedX, source.y() - projectedY);
            if (offset < bestDistance) {
                bestDistance = offset;
                bestArc = arcBeforeSegment + fraction * segmentLength;
            }
            arcBeforeSegment += segmentLength;
        }
        if (!Double.isFinite(bestDistance)) {
            throw invalid("Trace " + station.traceId() + " has no usable segments");
        }
        return new Projection(bestArc, bestDistance);
    }

    private static List<RideConnection> buildRides(
            Map<String, List<ProjectedStation>> stationsByTrace,
            Map<String, Trace> traces) throws IOException {
        List<RideConnection> rides = new ArrayList<>();
        Set<Long> pairs = new HashSet<>();
        for (String traceId : stationsByTrace.keySet().stream().sorted().toList()) {
            Trace trace = traces.get(traceId);
            List<ProjectedStation> ordered = stationsByTrace.get(traceId).stream()
                    .sorted(Comparator.comparingDouble(ProjectedStation::arcMeters)
                            .thenComparingInt(station -> station.station().id()))
                    .toList();
            for (int i = 1; i < ordered.size(); i++) {
                ProjectedStation previous = ordered.get(i - 1);
                ProjectedStation next = ordered.get(i);
                double arcDistance = next.arcMeters() - previous.arcMeters();
                int distanceMeters = (int) Math.round(arcDistance);
                if (distanceMeters <= 0) {
                    throw invalid("Stations " + previous.station().id() + " and " + next.station().id()
                            + " project to the same position on " + trace.id());
                }

                Point from = project(previous.station().longitude(), previous.station().latitude());
                Point to = project(next.station().longitude(), next.station().latitude());
                double straightDistance = distance(from, to);
                double ratio = straightDistance == 0 ? Double.POSITIVE_INFINITY : arcDistance / straightDistance;
                if (distanceMeters > 3_000 || ratio > 2) {
                    LOGGER.log(
                            System.Logger.Level.WARNING,
                            "Long or curved RIDE on {0}: stations {1}-{2}, arc {3} m, straight {4} m",
                            trace.id(),
                            previous.station().id(),
                            next.station().id(),
                            distanceMeters,
                            Math.round(straightDistance));
                }

                int fromId = Math.min(previous.station().id(), next.station().id());
                int toId = Math.max(previous.station().id(), next.station().id());
                long pair = ((long) fromId << 32) | (toId & 0xFFFF_FFFFL);
                if (!pairs.add(pair)) {
                    throw invalid("Duplicate RIDE connection between stations " + fromId + " and " + toId);
                }
                rides.add(new RideConnection(fromId, toId, trace.trunkLetter(), distanceMeters));
            }
        }
        return rides.stream()
                .sorted(Comparator.comparingInt(RideConnection::fromStationId)
                        .thenComparingInt(RideConnection::toStationId))
                .toList();
    }

    private static Point project(double longitude, double latitude) {
        double x = longitude * 111_320 * PROJECTION_COS_LATITUDE;
        double y = latitude * 110_574;
        return new Point(longitude, latitude, x, y);
    }

    private static double distance(Point first, Point second) {
        return Math.hypot(first.x() - second.x(), first.y() - second.y());
    }

    private static String value(List<String> row, Map<String, Integer> columns, String column) {
        return row.get(columns.get(column));
    }

    private static int parseInt(String value, String field, int rowNumber) throws IOException {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            throw invalid("Invalid integer in station CSV field " + field + " at row " + rowNumber);
        }
    }

    private static double parseDouble(String value, String field, int rowNumber) throws IOException {
        try {
            double parsed = Double.parseDouble(value.trim());
            if (!Double.isFinite(parsed)) {
                throw new NumberFormatException("not finite");
            }
            return parsed;
        } catch (NumberFormatException exception) {
            throw invalid("Invalid number in station CSV field " + field + " at row " + rowNumber);
        }
    }

    private static Map<?, ?> object(Object value, String context) throws IOException {
        if (value instanceof Map<?, ?> map) {
            return map;
        }
        throw invalid("Expected object for " + context);
    }

    private static List<?> array(Object value, String context) throws IOException {
        if (value instanceof List<?> list) {
            return list;
        }
        throw invalid("Expected array for " + context);
    }

    private static String string(Object value, String context) throws IOException {
        if (value instanceof String string && !string.isBlank()) {
            return string;
        }
        throw invalid("Expected non-empty string for " + context);
    }

    private static int integer(Object value, String context) throws IOException {
        if (value instanceof BigDecimal decimal) {
            try {
                return decimal.intValueExact();
            } catch (ArithmeticException exception) {
                throw invalid("Expected integer for " + context);
            }
        }
        throw invalid("Expected integer for " + context);
    }

    private static double number(Object value, String context) throws IOException {
        if (value instanceof BigDecimal decimal) {
            double result = decimal.doubleValue();
            if (Double.isFinite(result)) {
                return result;
            }
        }
        throw invalid("Expected finite number for " + context);
    }

    private static IOException invalid(String message) {
        return new IOException("Invalid TransMilenio network data: " + message);
    }

    private record RawStation(
            int id,
            String name,
            double latitude,
            double longitude,
            String traceId,
            int operatingStage) {
    }

    private record Point(double longitude, double latitude, double x, double y) {
    }

    private record Trace(String id, String trunkLetter, String trunkName, List<Point> points) {
    }

    private record Projection(double arcMeters, double distanceMeters) {
    }

    private record ProjectedStation(RawStation station, double arcMeters) {
    }

    private record Attachment(int partIndex, int side, boolean reversed, double gapMeters) {
    }
}
