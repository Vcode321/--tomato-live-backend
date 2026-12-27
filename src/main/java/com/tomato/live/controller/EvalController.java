
package com.tomato.live.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.tomato.live.security.JwtService;

@RestController
@RequestMapping("/api/eval")
public class EvalController {

    private final JwtService jwtService;
    private final StringRedisTemplate redis;

    @Value("${app.eval-enabled:false}")
    private boolean enabled;

    public EvalController(JwtService jwtService,
                          StringRedisTemplate redis) {
        this.jwtService = jwtService;
        this.redis = redis;
    }

    @PostMapping("/actors")
    public Map<String, Object> actors(@RequestBody Map<String, Object> req) {

        if (!enabled) {
            throw new IllegalStateException("Evaluation endpoints disabled");
        }

        int riders = number(req, "riders");
        int restaurants = number(req, "restaurants");
        int customers = number(req, "customers");
        int capacity = number(req, "rider_capacity");

        if (riders < 0 || restaurants < 0 || customers < 0
                || riders + restaurants + customers > 500) {
            throw new IllegalArgumentException("Invalid actor count");
        }

        if (capacity <= 0) {
            capacity = 2;
        }

        Map<String, Object> near = getNear(req);

        double lat = ((Number) near.get("lat")).doubleValue();
        double lng = ((Number) near.get("lng")).doubleValue();

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("riders", makeRiders(riders, capacity, lat, lng));
        result.put("restaurants", makeRestaurants(restaurants, lat, lng));
        result.put("customers", make(customers, "CUSTOMER"));

        return result;
    }

    private Map<String, Object> getNear(Map<String, Object> req) {

        Object value = req.get("near");

        if (!(value instanceof Map<?, ?> near)
                || !(near.get("lat") instanceof Number)
                || !(near.get("lng") instanceof Number)) {
            throw new IllegalArgumentException(
                    "near must contain numeric lat and lng");
        }

        double lat = ((Number) near.get("lat")).doubleValue();
        double lng = ((Number) near.get("lng")).doubleValue();

        if (!Double.isFinite(lat) || lat < -90 || lat > 90
                || !Double.isFinite(lng) || lng < -180 || lng > 180) {
            throw new IllegalArgumentException("Invalid coordinates");
        }

        return Map.of("lat", lat, "lng", lng);
    }

    private int number(Map<String, Object> req, String key) {

        Object value = req.get(key);

        if (value == null) {
            return 0;
        }

        if (!(value instanceof Number)) {
            throw new IllegalArgumentException(key + " must be a number");
        }

        double number = ((Number) value).doubleValue();

        if (!Double.isFinite(number) || number < 0
                || number != Math.floor(number) || number > 500) {
            throw new IllegalArgumentException("Invalid " + key);
        }

        return (int) number;
    }

    private List<Map<String, Object>> makeRiders(
            int count, int capacity, double lat, double lng) {

        List<Map<String, Object>> actors = new ArrayList<>();

        for (int i = 0; i < count; i++) {

            String id = "rider-" + UUID.randomUUID();

            double riderLat = lat + (i * 0.0002);
            double riderLng = lng + (i * 0.0002);

            redis.opsForGeo().add(
                    "riders:geo",
                    new RedisGeoCommands.GeoLocation<>(
                            id, new Point(riderLng, riderLat)));

            redis.opsForValue().set(
                    "rider:last_seen:" + id,
                    java.time.Instant.now().toString());

            redis.opsForValue().set(
                    "rider:capacity:" + id,
                    String.valueOf(capacity));

            redis.opsForValue().set(
                    "rider:active_orders:" + id, "0");

            Map<String, Object> actor = new LinkedHashMap<>();
            actor.put("id", id);
            actor.put("token", jwtService.generateToken(id, "RIDER"));
            actor.put("capacity", capacity);

            actors.add(actor);
        }

        return actors;
    }

    private List<Map<String, Object>> makeRestaurants(
            int count, double lat, double lng) {

        List<Map<String, Object>> actors = new ArrayList<>();

        for (int i = 0; i < count; i++) {

            String id = "restaurant-" + UUID.randomUUID();

            double restaurantLat = lat + (i * 0.0001);
            double restaurantLng = lng + (i * 0.0001);

            redis.opsForValue().set(
                    "restaurant:location:" + id,
                    restaurantLat + "," + restaurantLng);

            Map<String, Object> actor = new LinkedHashMap<>();
            actor.put("id", id);
            actor.put("token", jwtService.generateToken(id, "RESTAURANT"));

            actors.add(actor);
        }

        return actors;
    }

    private List<Map<String, Object>> make(int count, String role) {

        List<Map<String, Object>> actors = new ArrayList<>();

        for (int i = 0; i < count; i++) {

            String id = role.toLowerCase() + "-" + UUID.randomUUID();

            Map<String, Object> actor = new LinkedHashMap<>();
            actor.put("id", id);
            actor.put("token", jwtService.generateToken(id, role));

            actors.add(actor);
        }

        return actors;
    }
}
