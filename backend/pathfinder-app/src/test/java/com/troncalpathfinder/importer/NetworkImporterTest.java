package com.troncalpathfinder.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NetworkImporterTest {
    private final NetworkImporter importer = new NetworkImporter();

    @TempDir
    Path tempDir;

    @Test
    void stitchesUnorderedMultilinePartsAndOrdersStationsAlongTheRoute() throws IOException {
        Path stations = tempDir.resolve("stations.csv");
        Path traces = tempDir.resolve("traces.geojson");
        writeSmallDataset(stations, traces, """
                num_est,nom_est,latitud,longitud,id_trazado,eta_oper,esta_oper
                00100,"Ávila, Norte",4.65,-74.02,TZ001,3,1
                00101,NQS,4.65,-74.015,TZ001,2,1
                00102,Sur,4.65,-74.005,TZ001,1,1
                00103,Final,4.65,-73.99,TZ001,4,1
                """, """
                {"type":"FeatureCollection","features":[{
                  "type":"Feature","properties":{"id_trazado":"TZ001","le_troncal":"A","nom_tronc":"Caracas","tipo_tra":1},
                  "geometry":{"type":"MultiLineString","coordinates":[
                    [[-74.01,4.65,0],[-74.005,4.65,0],[-74.0,4.65,0],[-73.99,4.65,0]],
                    [[-74.015,4.65,0],[-74.02,4.65,0]],
                    [[-74.01,4.65,0],[-74.015,4.65,0]]
                  ]}
                }]}
                """);

        NetworkDefinition network = importer.importFiles(stations, traces, Set.of());

        assertEquals(4, network.stations().size());
        assertEquals("avila norte", network.stations().getFirst().nameNorm());
        assertEquals(3, network.rides().size());
        assertEquals(Set.of("100-101", "101-102", "102-103"), network.rides().stream()
                .map(ride -> ride.fromStationId() + "-" + ride.toStationId())
                .collect(java.util.stream.Collectors.toSet()));
        assertTrue(network.stations().get(0).closedByDataset());
        assertFalse(network.stations().get(1).closedByDataset());
        assertTrue(network.stations().get(3).closedByDataset());
        assertTrue(network.rides().stream().allMatch(ride -> ride.distanceMeters() > 0));
    }

    @Test
    void rejectsStationMoreThanFourHundredMetersFromItsTrace() throws IOException {
        Path stations = tempDir.resolve("stations.csv");
        Path traces = tempDir.resolve("traces.geojson");
        writeSmallDataset(stations, traces, """
                num_est,nom_est,latitud,longitud,id_trazado,eta_oper,esta_oper
                1234,Far station,4.66,-74.0,TZ001,1,1
                """, lineStringGeoJson());

        IOException exception = assertThrows(IOException.class, () -> importer.importFiles(stations, traces, Set.of()));

        assertTrue(exception.getMessage().contains("1234"));
        assertTrue(exception.getMessage().contains("maximum is 400 m"));
    }

    @Test
    void rejectsDuplicateStationIdsEvenWhenCsvUsesDifferentZeroPadding() throws IOException {
        Path stations = tempDir.resolve("stations.csv");
        Path traces = tempDir.resolve("traces.geojson");
        writeSmallDataset(stations, traces, """
                num_est,nom_est,latitud,longitud,id_trazado,eta_oper,esta_oper
                00123,First,4.65,-74.0,TZ001,1,1
                123,Second,4.65,-73.99,TZ001,1,1
                """, lineStringGeoJson());

        IOException exception = assertThrows(IOException.class, () -> importer.importFiles(stations, traces, Set.of()));

        assertTrue(exception.getMessage().contains("Duplicate station num_est: 123"));
    }

    @Test
    void keepsShortestGeometryWhenPartsShareBothEndpoints() throws IOException {
        Path stations = tempDir.resolve("stations.csv");
        Path traces = tempDir.resolve("traces.geojson");
        writeSmallDataset(stations, traces, """
                num_est,nom_est,latitud,longitud,id_trazado,eta_oper,esta_oper
                100,Start,4.65,-74.0,TZ001,1,1
                101,Join,4.65,-73.995,TZ001,1,1
                102,End,4.65,-73.985,TZ001,1,1
                """, """
                {"type":"FeatureCollection","features":[{
                  "type":"Feature","properties":{"id_trazado":"TZ001","le_troncal":"A","nom_tronc":"Caracas","tipo_tra":1},
                  "geometry":{"type":"MultiLineString","coordinates":[
                    [[-73.995,4.65,0],[-73.985,4.65,0],[-73.975,4.65,0],[-73.965,4.65,0]],
                    [[-74.0,4.65,0],[-73.9975,4.654,0],[-73.995,4.65,0]],
                    [[-74.0,4.65,0],[-73.9975,4.651,0],[-73.995,4.65,0]]
                  ]}
                }]}
                """);

        NetworkDefinition network = importer.importFiles(stations, traces, Set.of());

        NetworkDefinition.RideConnection startToJoin = network.rides().stream()
                .filter(ride -> ride.fromStationId() == 100 && ride.toStationId() == 101)
                .findFirst()
                .orElseThrow();
        assertTrue(startToJoin.distanceMeters() >= 550);
        assertTrue(startToJoin.distanceMeters() < 650);
    }

    @Test
    void rejectsRideThatWouldCrossABridgedGeometryGap() throws IOException {
        Path stations = tempDir.resolve("stations.csv");
        Path traces = tempDir.resolve("traces.geojson");
        writeSmallDataset(stations, traces, """
                num_est,nom_est,latitud,longitud,id_trazado,eta_oper,esta_oper
                100,Before gap,4.65,-74.01,TZ001,1,1
                101,After gap,4.65,-74.0,TZ001,1,1
                """, """
                {"type":"FeatureCollection","features":[{
                  "type":"Feature","properties":{"id_trazado":"TZ001","le_troncal":"A","nom_tronc":"Caracas","tipo_tra":1},
                  "geometry":{"type":"MultiLineString","coordinates":[
                    [[-74.02,4.65,0],[-74.01,4.65,0]],
                    [[-74.0,4.65,0],[-73.99,4.65,0]]
                  ]}
                }]}
                """);

        IOException exception = assertThrows(IOException.class, () -> importer.importFiles(stations, traces, Set.of()));

        assertTrue(exception.getMessage().contains("cross bridged geometry gap"));
        assertTrue(exception.getMessage().contains("stations 100 and 101"));
    }

    @Test
    void importsCurrentSnapshotUsingHaversineForShortBridgedGap() throws IOException {
        Path data = Path.of("..", "..", "data", "raw");

        NetworkDefinition network = importer.importFiles(
                data.resolve("Estaciones_Troncales_de_TRANSMILENIO.csv"),
                data.resolve("Trazados_Troncales_de_TRANSMILENIO.geojson"));

        assertEquals(149, network.stations().size());
        assertEquals(7, network.stations().stream().filter(NetworkDefinition.Station::closedByDataset).count());
        assertEquals(12, network.trunks().size());
        NetworkDefinition.RideConnection bridgedRide = network.rides().stream()
                .filter(ride -> ride.fromStationId() == 5002 && ride.toStationId() == 5005)
                .findFirst()
                .orElseThrow();
        assertTrue(bridgedRide.distanceMeters() >= 900);
        assertTrue(bridgedRide.distanceMeters() <= 920);
    }

    @Test
    void generatesCandidatesIncludingConfirmedDatasetInterchanges() throws IOException {
        Path data = Path.of("..", "..", "data", "raw");
        Path output = tempDir.resolve("network_links.candidates.csv");

        int candidateCount = importer.writeLinkCandidates(
                data.resolve("Estaciones_Troncales_de_TRANSMILENIO.csv"),
                data.resolve("Trazados_Troncales_de_TRANSMILENIO.geojson"),
                output);
        List<List<String>> rows = CsvReader.parse(Files.readString(output));

        assertTrue(candidateCount > 0);
        assertEquals(
                List.of("from_station", "to_station", "distance_m", "from_name", "from_trace",
                        "to_name", "to_trace", "reason"),
                rows.getFirst());
        assertTrue(rows.stream().anyMatch(row -> row.getFirst().equals("6111") && row.get(1).equals("14005")));
        assertTrue(rows.stream().anyMatch(row -> row.getFirst().equals("7111") && row.get(1).equals("12003")));
        assertTrue(rows.stream().anyMatch(row -> row.getFirst().equals("9110") && row.get(1).equals("14003")));
        assertTrue(rows.stream().anyMatch(row -> row.getFirst().equals("14001")
                && row.get(1).equals("14003")
                && row.get(7).contains("shared_endpoint:avenida caracas")));
        assertFalse(rows.stream().anyMatch(row -> row.getFirst().equals("5002") && row.get(1).equals("14003")));
    }

    @Test
    void importsFullSnapshotWithReviewedLinksAsOneStructuralComponent() throws IOException {
        Path data = Path.of("..", "..", "data");
        NetworkDefinition network = importer.importFiles(
                data.resolve("raw").resolve("Estaciones_Troncales_de_TRANSMILENIO.csv"),
                data.resolve("raw").resolve("Trazados_Troncales_de_TRANSMILENIO.geojson"),
                data.resolve("network_links.csv"));

        assertEquals(149, network.stations().size());
        assertEquals(7, network.stations().stream().filter(NetworkDefinition.Station::closedByDataset).count());
        assertEquals(21, network.transfers().size());
        assertTrue(network.transfers().stream()
                .anyMatch(transfer -> transfer.fromStationId() == 8002 && transfer.toStationId() == 9004));
        for (String pair : List.of("7010-7506", "7111-7112", "9001-9005", "10008-10009", "9108-9109")) {
            assertTrue(network.rides().stream()
                    .anyMatch(ride -> (ride.fromStationId() + "-" + ride.toStationId()).equals(pair)));
        }
    }

    private void writeSmallDataset(Path stations, Path traces, String csv, String geoJson) throws IOException {
        Files.writeString(stations, csv);
        Files.writeString(traces, geoJson);
    }

    private String lineStringGeoJson() {
        return """
                {"type":"FeatureCollection","features":[{
                  "type":"Feature","properties":{"id_trazado":"TZ001","le_troncal":"A","nom_tronc":"Caracas","tipo_tra":1},
                  "geometry":{"type":"LineString","coordinates":[[-74.01,4.65,0],[-74.0,4.65,0],[-73.99,4.65,0]]}
                }]}
                """;
    }
}
