package com.troncalpathfinder.api;

import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/routes")
public final class RouteController {
    private final RouteService routeService;

    public RouteController(RouteService routeService) {
        this.routeService = routeService;
    }

    @PostMapping
    public RouteService.RouteResponse route(@RequestBody RouteService.RouteRequest request) {
        return routeService.route(request);
    }

    @PostMapping("/compare")
    public RouteService.CompareResponse compare(@RequestBody CompareRequest request) {
        return routeService.compare(request);
    }

    public record CompareRequest(Integer originId, Integer destinationId,
                                 List<Integer> closedStationIds, Integer transferPenaltySeconds) { }
}
