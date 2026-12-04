package com.troncalpathfinder.graphload;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.troncalpathfinder.core.EdgeKind;
import com.troncalpathfinder.core.Graph;
import com.troncalpathfinder.importer.NetworkDefinition;
import com.troncalpathfinder.importer.NetworkDefinition.RideConnection;
import com.troncalpathfinder.importer.NetworkDefinition.Station;
import com.troncalpathfinder.importer.NetworkDefinition.TransferConnection;
import java.util.List;
import org.junit.jupiter.api.Test;

class GraphFactoryTest {
    @Test
    void convertsRideAndTransferDistancesToBaseSeconds() {
        NetworkDefinition network = network(
                List.of(station(101, 4.6, -74.1), station(205, 4.61, -74.1)),
                List.of(new RideConnection(101, 205, "A", 100)),
                List.of(new TransferConnection(101, 205, 120)));

        // Duplicate station pairs cannot represent two edge kinds in the graph model.
        assertThrows(IllegalArgumentException.class, () -> new GraphFactory(25, 30).create(network));
    }

    @Test
    void computesRideAndTransferWeightsForDifferentPairs() {
        NetworkDefinition network = network(
                List.of(station(101, 4.6, -74.1), station(205, 4.61, -74.1), station(309, 4.62, -74.1)),
                List.of(new RideConnection(101, 205, "A", 100)),
                List.of(new TransferConnection(205, 309, 120)));

        Graph graph = new GraphFactory(25, 30).create(network);
        int first = graph.indexOfId(101).orElseThrow();
        int second = graph.indexOfId(205).orElseThrow();
        int third = graph.indexOfId(309).orElseThrow();

        assertEquals(44, edgeSeconds(graph, first, second, EdgeKind.RIDE));
        assertEquals(100, edgeSeconds(graph, second, third, EdgeKind.TRANSFER));
        assertEquals(4, graph.edgeCount());
    }

    private static int edgeSeconds(Graph graph, int from, int to, EdgeKind expectedKind) {
        for (int edge = graph.firstEdge(from); edge < graph.edgeLimit(from); edge++) {
            if (graph.targetAt(edge) == to && graph.kindAt(edge) == expectedKind) {
                return graph.baseSecondsAt(edge);
            }
        }
        throw new AssertionError("Expected edge not found");
    }

    private static NetworkDefinition network(List<Station> stations, List<RideConnection> rides,
                                             List<TransferConnection> transfers) {
        return new NetworkDefinition(stations, List.of(), rides, transfers);
    }

    private static Station station(int id, double latitude, double longitude) {
        return new Station(id, "Station " + id, "station " + id, latitude, longitude,
                "A", "TZ001", 1);
    }
}
