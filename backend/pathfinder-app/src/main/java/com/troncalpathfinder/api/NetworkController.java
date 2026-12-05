package com.troncalpathfinder.api;

import com.troncalpathfinder.graphload.NetworkGraphProvider;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public final class NetworkController {
    private static final String ATTRIBUTION =
            "Datos: TRANSMILENIO S.A., portal de datos abiertos (CC BY-SA 4.0). Modificados: red derivada, tiempos estimados.";

    private final JdbcClient jdbc;
    private final NetworkGraphProvider graphProvider;
    private final double rideSpeedKmh;
    private final int dwellSeconds;

    public NetworkController(
            JdbcClient jdbc,
            NetworkGraphProvider graphProvider,
            @Value("${pathfinder.graph.ride-speed-kmh:25}") double rideSpeedKmh,
            @Value("${pathfinder.graph.dwell-seconds:30}") int dwellSeconds) {
        this.jdbc = jdbc;
        this.graphProvider = graphProvider;
        this.rideSpeedKmh = rideSpeedKmh;
        this.dwellSeconds = dwellSeconds;
    }

    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse("UP");
    }

    @GetMapping("/meta")
    public MetaResponse meta() {
        DatasetRow dataset = jdbc.sql("""
                        SELECT source_name, source_url, license, fetched_on, content_sha256,
                               station_count, connection_count
                        FROM dataset_version ORDER BY imported_at DESC, id DESC LIMIT 1
                        """)
                .query((rs, row) -> new DatasetRow(rs.getString("source_name"), rs.getString("source_url"),
                        rs.getString("license"), rs.getObject("fetched_on", java.time.LocalDate.class),
                        rs.getString("content_sha256"), rs.getInt("station_count"), rs.getInt("connection_count")))
                .optional().orElse(null);
        if (dataset == null) {
            return new MetaResponse(null, null, null, null, null, rideSpeedKmh, dwellSeconds, 300,
                    count("station"), count("connection"));
        }
        return new MetaResponse(dataset.contentHash(), dataset.fetchedOn(), dataset.sourceName(),
                dataset.sourceUrl(), dataset.license(), rideSpeedKmh, dwellSeconds, 300,
                dataset.stationCount(), dataset.connectionCount());
    }

    @GetMapping("/network")
    public ResponseEntity<NetworkResponse> network() {
        List<NetworkStation> stations = jdbc.sql("""
                        SELECT s.id, s.name, s.lat, s.lon, s.operating_stage,
                               t.letter, t.name AS trunk_name, t.color
                        FROM station s JOIN trunk t ON t.letter = s.trunk_letter ORDER BY s.id
                        """)
                .query((rs, row) -> new NetworkStation(rs.getInt("id"), rs.getString("name"),
                        rs.getDouble("lat"), rs.getDouble("lon"),
                        new TrunkDto(rs.getString("letter").trim(), rs.getString("trunk_name"), rs.getString("color")),
                        rs.getInt("operating_stage"), rs.getInt("operating_stage") == 3
                                || rs.getInt("operating_stage") == 4))
                .list();
        List<NetworkEdge> edges = jdbc.sql("""
                        SELECT from_station, to_station, kind, trunk_letter FROM connection
                        ORDER BY from_station, to_station
                        """)
                .query((rs, row) -> new NetworkEdge(rs.getInt("from_station"), rs.getInt("to_station"),
                        rs.getString("kind"), rs.getString("trunk_letter") == null
                                ? null : rs.getString("trunk_letter").trim()))
                .list();
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1)))
                .body(new NetworkResponse(stations, edges));
    }

    @GetMapping("/stations")
    public List<StationSuggestion> stations(@RequestParam(defaultValue = "") String q) {
        String normalized = normalize(q);
        if (normalized.isBlank()) return List.of();
        return jdbc.sql("""
                        SELECT id, name FROM station
                        WHERE position(:query IN name_norm) > 0
                        ORDER BY CASE WHEN name_norm LIKE :prefix THEN 0 ELSE 1 END, name_norm, id
                        LIMIT 8
                        """)
                .param("query", normalized)
                .param("prefix", normalized + "%")
                .query((rs, row) -> new StationSuggestion(rs.getInt("id"), rs.getString("name")))
                .list();
    }

    private long count(String table) {
        return jdbc.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single();
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", " ").trim().replaceAll("\\s+", " ");
    }

    public record HealthResponse(String status) { }
    public record MetaResponse(String version, java.time.LocalDate fetchedOn, String sourceName,
                               String sourceUrl, String license, String attribution,
                               double rideSpeedKmh, int dwellSeconds, int defaultTransferPenaltySeconds,
                               long stationCount, long connectionCount) {
        public MetaResponse(String version, java.time.LocalDate fetchedOn, String sourceName,
                            String sourceUrl, String license, double rideSpeedKmh, int dwellSeconds,
                            int defaultTransferPenaltySeconds, long stationCount, long connectionCount) {
            this(version, fetchedOn, sourceName, sourceUrl, license, ATTRIBUTION,
                    rideSpeedKmh, dwellSeconds, defaultTransferPenaltySeconds, stationCount, connectionCount);
        }
    }
    public record TrunkDto(String letter, String name, String color) { }
    public record NetworkStation(int id, String name, double lat, double lon, TrunkDto trunk,
                                 int operatingStage, boolean closedByDataset) { }
    public record NetworkEdge(int from, int to, String kind, String trunk) { }
    public record NetworkResponse(List<NetworkStation> stations, List<NetworkEdge> edges) { }
    public record StationSuggestion(int id, String name) { }
    private record DatasetRow(String sourceName, String sourceUrl, String license,
                              java.time.LocalDate fetchedOn, String contentHash,
                              int stationCount, int connectionCount) { }
}
