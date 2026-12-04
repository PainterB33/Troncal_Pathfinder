package com.troncalpathfinder.importer;

import static com.troncalpathfinder.importer.NetworkDefinition.RideConnection;
import static com.troncalpathfinder.importer.NetworkDefinition.Station;
import static com.troncalpathfinder.importer.NetworkDefinition.TransferConnection;
import static com.troncalpathfinder.importer.NetworkDefinition.Trunk;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NetworkPersistenceService {
    private static final String SOURCE_NAME = "TransMilenio stations and trunk traces";
    private static final String SOURCE_URL =
            "https://datosabiertos-transmilenio.hub.arcgis.com/datasets/5365d814bbdd4062a59234eea7d70db7/about";
    private static final String LICENSE = "CC BY-SA 4.0";
    private static final LocalDate FETCHED_ON = LocalDate.of(2026, 12, 3);

    private final JdbcClient jdbcClient;
    private final NetworkImporter networkImporter;
    private final Path dataDirectory;

    public NetworkPersistenceService(
            JdbcClient jdbcClient,
            @Value("${pathfinder.import.data-directory:data}") String dataDirectory) {
        this.jdbcClient = jdbcClient;
        this.networkImporter = new NetworkImporter();
        this.dataDirectory = Path.of(dataDirectory);
    }

    @Transactional(rollbackFor = IOException.class)
    public ImportSummary importDataset() throws IOException {
        Path stationsFile = dataDirectory.resolve("raw").resolve("Estaciones_Troncales_de_TRANSMILENIO.csv");
        Path tracesFile = dataDirectory.resolve("raw").resolve("Trazados_Troncales_de_TRANSMILENIO.geojson");
        Path linksFile = dataDirectory.resolve("network_links.csv");
        String contentHash = contentHash(List.of(stationsFile, tracesFile, linksFile));
        NetworkDefinition network = networkImporter.importFiles(stationsFile, tracesFile, linksFile);

        upsertTrunks(network.trunks());
        upsertStations(network.stations());
        jdbcClient.sql("DELETE FROM connection").update();
        insertRides(network.rides());
        insertTransfers(network.transfers());

        int connectionCount = network.rides().size() + network.transfers().size();
        jdbcClient.sql("""
                        INSERT INTO dataset_version
                            (source_name, source_url, license, fetched_on, content_sha256, station_count, connection_count)
                        VALUES
                            (:sourceName, :sourceUrl, :license, :fetchedOn, :contentHash, :stationCount, :connectionCount)
                        ON CONFLICT (content_sha256) DO NOTHING
                        """)
                .param("sourceName", SOURCE_NAME)
                .param("sourceUrl", SOURCE_URL)
                .param("license", LICENSE)
                .param("fetchedOn", FETCHED_ON)
                .param("contentHash", contentHash)
                .param("stationCount", network.stations().size())
                .param("connectionCount", connectionCount)
                .update();
        long versionId = jdbcClient.sql("SELECT id FROM dataset_version WHERE content_sha256 = :contentHash")
                .param("contentHash", contentHash)
                .query(Long.class)
                .single();

        ImportSummary summary = new ImportSummary(
                versionId,
                contentHash,
                network.stations().size(),
                network.trunks().size(),
                network.rides().size(),
                network.transfers().size(),
                connectionCount);
        return summary;
    }

    private void upsertTrunks(List<Trunk> trunks) {
        for (Trunk trunk : trunks) {
            jdbcClient.sql("""
                            INSERT INTO trunk (letter, name, color)
                            VALUES (:letter, :name, :color)
                            ON CONFLICT (letter) DO UPDATE
                            SET name = EXCLUDED.name, color = EXCLUDED.color
                            """)
                    .param("letter", trunk.letter())
                    .param("name", trunk.name())
                    .param("color", trunk.color())
                    .update();
        }
    }

    private void upsertStations(List<Station> stations) {
        for (Station station : stations) {
            jdbcClient.sql("""
                            INSERT INTO station
                                (id, name, name_norm, lat, lon, trunk_letter, trazado_id, operating_stage)
                            VALUES
                                (:id, :name, :nameNorm, :latitude, :longitude, :trunkLetter, :traceId, :operatingStage)
                            ON CONFLICT (id) DO UPDATE SET
                                name = EXCLUDED.name,
                                name_norm = EXCLUDED.name_norm,
                                lat = EXCLUDED.lat,
                                lon = EXCLUDED.lon,
                                trunk_letter = EXCLUDED.trunk_letter,
                                trazado_id = EXCLUDED.trazado_id,
                                operating_stage = EXCLUDED.operating_stage
                            """)
                    .param("id", station.id())
                    .param("name", station.name())
                    .param("nameNorm", station.nameNorm())
                    .param("latitude", station.latitude())
                    .param("longitude", station.longitude())
                    .param("trunkLetter", station.trunkLetter())
                    .param("traceId", station.traceId())
                    .param("operatingStage", station.operatingStage())
                    .update();
        }
    }

    private void insertRides(List<RideConnection> rides) {
        for (RideConnection ride : rides) {
            jdbcClient.sql("""
                            INSERT INTO connection (from_station, to_station, kind, trunk_letter, distance_m)
                            VALUES (:fromStation, :toStation, 'RIDE', :trunkLetter, :distanceMeters)
                            """)
                    .param("fromStation", ride.fromStationId())
                    .param("toStation", ride.toStationId())
                    .param("trunkLetter", ride.trunkLetter())
                    .param("distanceMeters", ride.distanceMeters())
                    .update();
        }
    }

    private void insertTransfers(List<TransferConnection> transfers) {
        for (TransferConnection transfer : transfers) {
            jdbcClient.sql("""
                            INSERT INTO connection (from_station, to_station, kind, trunk_letter, distance_m)
                            VALUES (:fromStation, :toStation, 'TRANSFER', NULL, :distanceMeters)
                            """)
                    .param("fromStation", transfer.fromStationId())
                    .param("toStation", transfer.toStationId())
                    .param("distanceMeters", transfer.distanceMeters())
                    .update();
        }
    }

    private static String contentHash(List<Path> files) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (Path file : files) {
                digest.update(file.getFileName().toString().getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(Files.readAllBytes(file));
                digest.update((byte) 0);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public record ImportSummary(
            long versionId,
            String contentHash,
            int stationCount,
            int trunkCount,
            int rideCount,
            int transferCount,
            int connectionCount) {
    }
}
