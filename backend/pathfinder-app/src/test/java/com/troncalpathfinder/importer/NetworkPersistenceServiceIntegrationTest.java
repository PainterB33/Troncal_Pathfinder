package com.troncalpathfinder.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.troncalpathfinder.core.Graph;
import com.troncalpathfinder.graphload.GraphFactory;
import com.troncalpathfinder.graphload.NetworkGraphProvider;
import com.troncalpathfinder.importer.NetworkDefinition;
import com.troncalpathfinder.importer.NetworkImporter;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(properties = "spring.main.web-application-type=none")
class NetworkPersistenceServiceIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private NetworkPersistenceService networkPersistenceService;

    @Autowired
    private NetworkGraphProvider networkGraphProvider;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("pathfinder.import.data-directory", NetworkPersistenceServiceIntegrationTest::dataDirectory);
        registry.add(
                "spring.flyway.locations",
                () -> "filesystem:" + Path.of(dataDirectory()).getParent()
                        .resolve("backend/pathfinder-app/src/main/resources/db/migration"));
    }

    @Test
    void repeatedImportUpdatesExistingRowsAndRecordsOnlyOneDatasetVersion() throws Exception {
        assertEquals(149, count("station"));
        assertEquals(159, count("connection"));
        assertEquals(1, count("dataset_version"));

        NetworkPersistenceService.ImportSummary first = networkPersistenceService.importDataset();
        NetworkPersistenceService.ImportSummary second = networkPersistenceService.importDataset();

        assertEquals(first.contentHash(), second.contentHash());
        assertEquals(first.versionId(), second.versionId());
        assertEquals(first.stationCount(), count("station"));
        assertEquals(first.connectionCount(), count("connection"));
        assertEquals(1, count("dataset_version"));
    }

    @Test
    void graphLoadedFromPostgresIsIdenticalToGraphBuiltFromSourceFiles() throws Exception {
        Path data = Path.of(dataDirectory());
        NetworkDefinition definition = new NetworkImporter().importFiles(
                data.resolve("raw/Estaciones_Troncales_de_TRANSMILENIO.csv"),
                data.resolve("raw/Trazados_Troncales_de_TRANSMILENIO.geojson"),
                data.resolve("network_links.csv"));
        Graph fromFiles = new GraphFactory(25, 30).create(definition);
        Graph fromDatabase = networkGraphProvider.getGraph();

        assertEquals(149, fromDatabase.nodeCount());
        assertEquals(fromFiles.nodeCount(), fromDatabase.nodeCount());
        assertEquals(fromFiles.edgeCount(), fromDatabase.edgeCount());
        for (int node = 0; node < fromFiles.nodeCount(); node++) {
            assertEquals(fromFiles.idAt(node), fromDatabase.idAt(node));
            assertEquals(fromFiles.latitudeAt(node), fromDatabase.latitudeAt(node), 0.0);
            assertEquals(fromFiles.longitudeAt(node), fromDatabase.longitudeAt(node), 0.0);
            assertEquals(fromFiles.edgeLimit(node) - fromFiles.firstEdge(node),
                    fromDatabase.edgeLimit(node) - fromDatabase.firstEdge(node));
            for (int edge = 0; edge < fromFiles.edgeLimit(node) - fromFiles.firstEdge(node); edge++) {
                int fileEdge = fromFiles.firstEdge(node) + edge;
                int databaseEdge = fromDatabase.firstEdge(node) + edge;
                assertEquals(fromFiles.idAt(fromFiles.targetAt(fileEdge)),
                        fromDatabase.idAt(fromDatabase.targetAt(databaseEdge)));
                assertEquals(fromFiles.kindAt(fileEdge), fromDatabase.kindAt(databaseEdge));
                assertEquals(fromFiles.baseSecondsAt(fileEdge), fromDatabase.baseSecondsAt(databaseEdge));
            }
        }
    }

    private long count(String table) {
        return jdbcClient.sql("SELECT COUNT(*) FROM " + table)
                .query(Long.class)
                .single();
    }

    private static String dataDirectory() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path candidate = current.resolve("data");
            if (Files.isDirectory(candidate.resolve("raw"))) {
                return candidate.toString();
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Could not locate repository data/raw directory");
    }
}
