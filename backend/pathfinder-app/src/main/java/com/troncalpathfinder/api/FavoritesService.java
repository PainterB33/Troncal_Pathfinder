package com.troncalpathfinder.api;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public final class FavoritesService {
    private static final List<String> ALGORITHMS = List.of("BFS", "DIJKSTRA", "ASTAR");

    private final JdbcClient jdbc;

    public FavoritesService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<FavoriteResponse> list(long userId) {
        return jdbc.sql("""
                        SELECT f.id, f.algorithm, f.created_at,
                               o.id AS origin_id, o.name AS origin_name,
                               d.id AS destination_id, d.name AS destination_name
                        FROM favorite_route f
                        JOIN station o ON o.id = f.origin_id
                        JOIN station d ON d.id = f.destination_id
                        WHERE f.user_id = :userId
                        ORDER BY f.created_at DESC, f.id DESC
                        """)
                .param("userId", userId)
                .query((rs, row) -> new FavoriteResponse(rs.getLong("id"),
                        new StationSummary(rs.getInt("origin_id"), rs.getString("origin_name")),
                        new StationSummary(rs.getInt("destination_id"), rs.getString("destination_name")),
                        rs.getString("algorithm"), rs.getTimestamp("created_at").toInstant()))
                .list();
    }

    public FavoriteResponse create(long userId, FavoriteRequest request) {
        if (request == null) throw new InvalidRequestException("Request body is required");
        if (request.originId() == null || request.destinationId() == null) {
            throw new InvalidRequestException("originId and destinationId are required");
        }
        if (request.algorithm() == null) throw new InvalidRequestException("algorithm is required");
        String algorithm = request.algorithm().toUpperCase(Locale.ROOT);
        if (!ALGORITHMS.contains(algorithm)) {
            throw new InvalidRequestException("algorithm must be BFS, DIJKSTRA, or ASTAR");
        }
        requireStation(request.originId());
        requireStation(request.destinationId());

        Optional<Long> insertedId = jdbc.sql("""
                        INSERT INTO favorite_route (user_id, origin_id, destination_id, algorithm)
                        VALUES (:userId, :originId, :destinationId, :algorithm)
                        ON CONFLICT (user_id, origin_id, destination_id, algorithm) DO NOTHING
                        RETURNING id
                        """)
                .param("userId", userId)
                .param("originId", request.originId())
                .param("destinationId", request.destinationId())
                .param("algorithm", algorithm)
                .query(Long.class)
                .optional();

        long favoriteId = insertedId.orElseGet(() -> jdbc.sql("""
                        SELECT id FROM favorite_route
                        WHERE user_id = :userId AND origin_id = :originId
                          AND destination_id = :destinationId AND algorithm = :algorithm
                        """)
                .param("userId", userId)
                .param("originId", request.originId())
                .param("destinationId", request.destinationId())
                .param("algorithm", algorithm)
                .query(Long.class)
                .single());
        return findFavorite(userId, favoriteId);
    }

    public void delete(long userId, long favoriteId) {
        int deleted = jdbc.sql("DELETE FROM favorite_route WHERE id = :id AND user_id = :userId")
                .param("id", favoriteId)
                .param("userId", userId)
                .update();
        if (deleted > 0) return;

        Long ownerId = jdbc.sql("SELECT user_id FROM favorite_route WHERE id = :id")
                .param("id", favoriteId)
                .query(Long.class)
                .optional()
                .orElseThrow(() -> new FavoriteNotFoundException(favoriteId));
        if (ownerId != userId) throw new FavoriteForbiddenException();
    }

    private void requireStation(int stationId) {
        jdbc.sql("SELECT id FROM station WHERE id = :id")
                .param("id", stationId)
                .query(Integer.class)
                .optional()
                .orElseThrow(() -> new StationNotFoundException(stationId));
    }

    private FavoriteResponse findFavorite(long userId, long favoriteId) {
        return jdbc.sql("""
                        SELECT f.id, f.algorithm, f.created_at,
                               o.id AS origin_id, o.name AS origin_name,
                               d.id AS destination_id, d.name AS destination_name
                        FROM favorite_route f
                        JOIN station o ON o.id = f.origin_id
                        JOIN station d ON d.id = f.destination_id
                        WHERE f.user_id = :userId AND f.id = :favoriteId
                        """)
                .param("userId", userId)
                .param("favoriteId", favoriteId)
                .query((rs, row) -> new FavoriteResponse(rs.getLong("id"),
                        new StationSummary(rs.getInt("origin_id"), rs.getString("origin_name")),
                        new StationSummary(rs.getInt("destination_id"), rs.getString("destination_name")),
                        rs.getString("algorithm"), rs.getTimestamp("created_at").toInstant()))
                .single();
    }

    public record FavoriteRequest(Integer originId, Integer destinationId, String algorithm) { }
    public record StationSummary(int id, String name) { }
    public record FavoriteResponse(long id, StationSummary origin, StationSummary destination,
                                   String algorithm, Instant createdAt) { }
}
