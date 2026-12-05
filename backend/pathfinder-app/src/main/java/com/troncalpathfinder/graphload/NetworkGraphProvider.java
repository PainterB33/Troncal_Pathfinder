package com.troncalpathfinder.graphload;

import com.troncalpathfinder.core.EdgeKind;
import com.troncalpathfinder.core.Graph;
import com.troncalpathfinder.importer.NetworkDefinition;
import com.troncalpathfinder.importer.NetworkDefinition.RideConnection;
import com.troncalpathfinder.importer.NetworkDefinition.Station;
import com.troncalpathfinder.importer.NetworkDefinition.TransferConnection;
import com.troncalpathfinder.importer.NetworkDefinition.Trunk;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Loads the persisted network into the immutable search graph after startup import completes. */
@Component
@Order(2)
public final class NetworkGraphProvider implements ApplicationRunner {
    private final JdbcClient jdbc;
    private final GraphFactory graphFactory;
    private final AtomicReference<Graph> graph = new AtomicReference<>();

    public NetworkGraphProvider(
            JdbcClient jdbc,
            @Value("${pathfinder.graph.ride-speed-kmh:25}") double rideSpeedKmh,
            @Value("${pathfinder.graph.dwell-seconds:30}") int dwellSeconds) {
        this.jdbc = jdbc;
        this.graphFactory = new GraphFactory(rideSpeedKmh, dwellSeconds);
    }

    @Override
    public void run(ApplicationArguments args) {
        graph.set(graphFactory.create(readNetwork()));
    }

    public Graph getGraph() {
        Graph current = graph.get();
        if (current == null) {
            throw new IllegalStateException("Network graph has not been loaded");
        }
        return current;
    }

    private NetworkDefinition readNetwork() {
        List<Trunk> trunks = jdbc.sql("SELECT letter, name, color FROM trunk ORDER BY letter")
                .query((rs, row) -> new Trunk(rs.getString("letter").trim(),
                        rs.getString("name"), rs.getString("color")))
                .list();
        List<Station> stations = jdbc.sql("""
                        SELECT id, name, name_norm, lat, lon, trunk_letter, trazado_id, operating_stage
                        FROM station ORDER BY id
                        """)
                .query((rs, row) -> new Station(rs.getInt("id"), rs.getString("name"),
                        rs.getString("name_norm"), rs.getDouble("lat"), rs.getDouble("lon"),
                        rs.getString("trunk_letter").trim(), rs.getString("trazado_id"),
                        rs.getInt("operating_stage")))
                .list();
        List<RideConnection> rides = new ArrayList<>();
        List<TransferConnection> transfers = new ArrayList<>();
        jdbc.sql("SELECT from_station, to_station, kind, trunk_letter, distance_m FROM connection ORDER BY from_station, to_station")
                .query((rs, row) -> {
                    int from = rs.getInt("from_station");
                    int to = rs.getInt("to_station");
                    if (EdgeKind.valueOf(rs.getString("kind")) == EdgeKind.RIDE) {
                        rides.add(new RideConnection(from, to, rs.getString("trunk_letter").trim(),
                                rs.getInt("distance_m")));
                    } else {
                        transfers.add(new TransferConnection(from, to, rs.getInt("distance_m")));
                    }
                    return 1;
                }).list();
        return new NetworkDefinition(stations, trunks, rides, transfers);
    }
}
