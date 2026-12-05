package com.troncalpathfinder.importer;

import java.io.IOException;
import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public final class NetworkImportRunner implements ApplicationRunner {
    private static final System.Logger LOGGER = System.getLogger(NetworkImportRunner.class.getName());

    private final JdbcClient jdbcClient;
    private final NetworkPersistenceService networkPersistenceService;
    private final Environment environment;
    private final boolean importOnStart;

    public NetworkImportRunner(
            JdbcClient jdbcClient,
            NetworkPersistenceService networkPersistenceService,
            Environment environment,
            @Value("${pathfinder.import.on-start:true}") boolean importOnStart) {
        this.jdbcClient = jdbcClient;
        this.networkPersistenceService = networkPersistenceService;
        this.environment = environment;
        this.importOnStart = importOnStart;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        boolean explicitImport = Arrays.asList(environment.getActiveProfiles()).contains("import")
                || args.getNonOptionArgs().contains("import");
        if (!explicitImport && !importOnStart) {
            LOGGER.log(System.Logger.Level.INFO, "Automatic network import is disabled");
            return;
        }

        long stationCount = jdbcClient.sql("SELECT COUNT(*) FROM station")
                .query(Long.class)
                .single();
        if (!explicitImport && stationCount > 0) {
            LOGGER.log(System.Logger.Level.INFO, "Skipping network import; station table already contains {0} rows",
                    stationCount);
            return;
        }
        NetworkPersistenceService.ImportSummary summary = networkPersistenceService.importDataset();
        LOGGER.log(
                System.Logger.Level.INFO,
                "Network import completed: dataset_version={0}, sha256={1}, stations={2}, trunks={3}, "
                        + "rides={4}, transfers={5}, connections={6}",
                summary.versionId(),
                summary.contentHash(),
                summary.stationCount(),
                summary.trunkCount(),
                summary.rideCount(),
                summary.transferCount(),
                summary.connectionCount());
    }
}
