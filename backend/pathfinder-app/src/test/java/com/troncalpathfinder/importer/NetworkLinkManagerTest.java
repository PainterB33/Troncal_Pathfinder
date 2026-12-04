package com.troncalpathfinder.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NetworkLinkManagerTest {
    @TempDir
    Path tempDir;

    @Test
    void appliesContinuationAndTransferLinksAndIncludesClosedStationsInConnectivity() throws IOException {
        Path links = tempDir.resolve("network_links.csv");
        Files.writeString(links, """
                from_station,to_station,kind,note
                101,200,continuation,Same trunk segment
                200,300,transfer,Trunk change
                """);

        NetworkDefinition linked = NetworkLinkManager.apply(links, connectedBaseNetwork());

        assertEquals(2, linked.rides().size());
        assertEquals(1, linked.transfers().size());
        assertEquals(200, linked.transfers().getFirst().fromStationId());
        assertEquals(300, linked.transfers().getFirst().toStationId());
        assertEquals(1, linked.stations().stream().filter(NetworkDefinition.Station::closedByDataset).count());
    }

    @Test
    void reportsAllDisconnectedComponents() {
        NetworkDefinition network = new NetworkDefinition(
                List.of(station(100, "One", "TZ001", "A", 1), station(200, "Two", "TZ002", "B", 3)),
                List.of(new NetworkDefinition.Trunk("A", "A", "#000000"),
                        new NetworkDefinition.Trunk("B", "B", "#FFFFFF")),
                List.of());

        IOException exception = assertThrows(IOException.class, () -> NetworkLinkManager.validateConnected(network));

        assertTrue(exception.getMessage().contains("2 disconnected components"));
        assertTrue(exception.getMessage().contains("100 (One)"));
        assertTrue(exception.getMessage().contains("200 (Two)"));
        assertTrue(exception.getMessage().contains("dataset closures are ignored"));
    }

    @Test
    void rejectsLinksWithUnorderedStationIds() throws IOException {
        Path links = tempDir.resolve("network_links.csv");
        Files.writeString(links, """
                from_station,to_station,kind,note
                200,101,continuation,Wrong order
                """);

        IOException exception = assertThrows(
                IOException.class, () -> NetworkLinkManager.apply(links, connectedBaseNetwork()));

        assertTrue(exception.getMessage().contains("from_station < to_station"));
    }

    private NetworkDefinition connectedBaseNetwork() {
        List<NetworkDefinition.Station> stations = List.of(
                station(100, "First", "TZ001", "A", 1),
                station(101, "Second", "TZ001", "A", 1),
                station(200, "Closed segment", "TZ002", "A", 3),
                station(300, "Other trunk", "TZ003", "B", 1));
        List<NetworkDefinition.Trunk> trunks = List.of(
                new NetworkDefinition.Trunk("A", "Trunk A", "#000000"),
                new NetworkDefinition.Trunk("B", "Trunk B", "#FFFFFF"));
        List<NetworkDefinition.RideConnection> rides = List.of(
                new NetworkDefinition.RideConnection(100, 101, "A", 1_000));
        return new NetworkDefinition(stations, trunks, rides);
    }

    private NetworkDefinition.Station station(int id, String name, String trace, String trunk, int stage) {
        return new NetworkDefinition.Station(
                id,
                name,
                name.toLowerCase(),
                4.65,
                -74.0 + id / 10_000.0,
                trunk,
                trace,
                stage);
    }
}
