
package com.tomato.live.controller;

import com.tomato.live.service.DispatchService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;

@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/riders")
public class LocationController {

    private final StringRedisTemplate redis;
    private final DispatchService dispatchService;

    public LocationController(
            StringRedisTemplate redis,
            DispatchService dispatchService) {
        this.redis = redis;
        this.dispatchService = dispatchService;
    }

    public record Location(double lat, double lng) {}

    @PostMapping("/{id}/location")
    public Map<String, Object> updateLocation(
            @PathVariable String id,
            @RequestBody Location location) {

        if (id == null || id.isBlank()
                || !Double.isFinite(location.lat())
                || !Double.isFinite(location.lng())
                || location.lat() < -90 || location.lat() > 90
                || location.lng() < -180 || location.lng() > 180) {
            throw new IllegalArgumentException("Invalid rider location");
        }

        redis.opsForGeo().add(
                "riders:geo",
                new RedisGeoCommands.GeoLocation<>(
                        id,
                        new Point(location.lng(), location.lat())
                )
        );

        redis.opsForValue().set(
                "rider:last_seen:" + id,
                Instant.now().toString()
        );
        
        dispatchService.retryDispatchForReadyOrders(id);
        
        return Map.of(
                "rider_id", id,
                "stored", true
        );
    }

    @GetMapping("/{id}/offers")
    public Map<String, Object> getOffers(@PathVariable String id) {
        return Map.of(
                "offers",
                dispatchService.getOffers(id)
        );
    }

    @PostMapping("/{id}/offers/{offerId}/accept")
    public Map<String, Object> acceptOffer(
            @PathVariable String id,
            @PathVariable String offerId) {

        return dispatchService.acceptOffer(id, offerId);
    }
}
