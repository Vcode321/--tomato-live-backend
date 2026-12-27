
package com.tomato.live.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tomato.live.model.OrderEntity;
import com.tomato.live.model.OrderStatus;
import com.tomato.live.repo.OrderRepository;

import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;


@Service
public class DispatchService {

    private static final String GEO_KEY = "riders:geo";
    private static final double SEARCH_RADIUS_KM = 5.0;
    private static final long OFFER_SECONDS = 30;

    private final StringRedisTemplate redis;
    private final OrderRepository orders;

    public DispatchService(StringRedisTemplate redis,
                           OrderRepository orders) {
        this.redis = redis;
        this.orders = orders;
    }

    public void startDispatch(String orderId) {
        dispatchNext(orderId);
    }

    private void dispatchNext(String orderId) {

        OrderEntity order = orders.findById(orderId).orElse(null);

        if (order == null || order.getStatus() != OrderStatus.READY
                || order.getRiderId() != null) {
            return;
        }

        String restaurantLocation =
                redis.opsForValue().get(
                        "restaurant:location:" + order.getRestaurantId());

        if (restaurantLocation == null) {
            return;
        }

        String[] coordinates = restaurantLocation.split(",");
        double lat = Double.parseDouble(coordinates[0]);
        double lng = Double.parseDouble(coordinates[1]);

        Set<String> tried = redis.opsForSet()
                .members("dispatch:tried:" + orderId);

        if (tried == null) {
            tried = Set.of();
        }

        var results = redis.opsForGeo().radius(
                GEO_KEY,
                new Circle(
                        new Point(lng, lat),
                        new Distance(SEARCH_RADIUS_KM, Metrics.KILOMETERS)),
                RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs()
                        .includeDistance()
                        .sortAscending());

        if (results == null) {
            return;
        }

        for (var result : results) {

            String riderId = result.getContent().getName();

            if (tried.contains(riderId)) {
                continue;
            }

            String lastSeen = redis.opsForValue()
                    .get("rider:last_seen:" + riderId);

            if (lastSeen == null) {
                continue;
            }

            Instant seenAt = Instant.parse(lastSeen);

            if (seenAt.isBefore(Instant.now().minusSeconds(60))) {
                continue;
            }

            int capacity = getInt("rider:capacity:" + riderId);
            int activeOrders = getInt("rider:active_orders:" + riderId);

            if (capacity <= 0 || activeOrders >= capacity) {
                continue;
            }

            createOffer(orderId, riderId);
            return;
        }

        redis.opsForValue().set(
                "dispatch:status:" + orderId, "NO_RIDER_AVAILABLE");
    }

    private void createOffer(String orderId, String riderId) {

        String offerId = UUID.randomUUID().toString();
        String offerKey = "offer:" + offerId;

        Map<String, String> data = new LinkedHashMap<>();
        data.put("offer_id", offerId);
        data.put("order_id", orderId);
        data.put("rider_id", riderId);
        data.put("status", "PENDING");
        data.put("expires_at",
                String.valueOf(Instant.now().plusSeconds(OFFER_SECONDS)
                        .toEpochMilli()));

        redis.opsForHash().putAll(offerKey, data);
        redis.opsForSet().add("rider:offers:" + riderId, offerId);
        redis.opsForSet().add("dispatch:active_offers", offerId);
        redis.opsForSet().add("dispatch:tried:" + orderId, riderId);

        redis.opsForValue().set(
                "dispatch:status:" + orderId, "OFFER_SENT");
    }

    public List<Map<String, Object>> getOffers(String riderId) {

        Set<String> offerIds =
                redis.opsForSet().members("rider:offers:" + riderId);

        List<Map<String, Object>> offers = new ArrayList<>();

        if (offerIds == null) {
            return offers;
        }

        for (String offerId : offerIds) {

            Map<Object, Object> data =
                    redis.opsForHash().entries("offer:" + offerId);

            if ("PENDING".equals(data.get("status"))) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("offer_id", offerId);
                item.put("order_id", data.get("order_id"));
                offers.add(item);
            }
        }

        return offers;
    }

    @Transactional
    public Map<String, Object> acceptOffer(String riderId, String offerId) {

        Map<Object, Object> offer =
                redis.opsForHash().entries("offer:" + offerId);

        if (offer.isEmpty()
                || !riderId.equals(offer.get("rider_id"))
                || !"PENDING".equals(offer.get("status"))) {
            return Map.of("accepted", false, "reason", "No active offer found");
        }

        long expiresAt = Long.parseLong(
                String.valueOf(offer.get("expires_at")));

        if (Instant.now().toEpochMilli() > expiresAt) {
            expireOffer(offerId, riderId);
            return Map.of("accepted", false, "reason", "Offer expired");
        }

        String orderId = String.valueOf(offer.get("order_id"));

        OrderEntity order = orders.findById(orderId).orElse(null);

        if (order == null || order.getStatus() != OrderStatus.READY
                || order.getRiderId() != null) {
            return Map.of("accepted", false, "reason", "Order is not available");
        }

        int capacity = getInt("rider:capacity:" + riderId);
        int activeOrders = getInt("rider:active_orders:" + riderId);

        if (capacity <= 0 || activeOrders >= capacity) {
            return Map.of("accepted", false, "reason", "Rider capacity full");
        }

        Boolean assigned = redis.opsForValue().setIfAbsent(
                "order:assigned:" + orderId, riderId);

        if (!Boolean.TRUE.equals(assigned)) {
            return Map.of("accepted", false, "reason", "Order already assigned");
        }

        order.setRiderId(riderId);
        orders.save(order);

        redis.opsForValue().increment("rider:active_orders:" + riderId);
        redis.opsForHash().put("offer:" + offerId, "status", "ACCEPTED");
        redis.opsForSet().remove("rider:offers:" + riderId, offerId);
        redis.opsForSet().remove("dispatch:active_offers", offerId);
        redis.opsForValue().set("dispatch:status:" + orderId, "ASSIGNED");

        return Map.of(
                "accepted", true,
                "order_id", orderId,
                "rider_id", riderId);
    }

    @Scheduled(fixedDelay = 1000)
    public void processOfferTimeouts() {

        Set<String> activeOffers =
                redis.opsForSet().members("dispatch:active_offers");

        if (activeOffers == null) {
            return;
        }

        for (String offerId : activeOffers) {

            Map<Object, Object> offer =
                    redis.opsForHash().entries("offer:" + offerId);

            if (offer.isEmpty()) {
                redis.opsForSet().remove("dispatch:active_offers", offerId);
                continue;
            }

            long expiresAt = Long.parseLong(
                    String.valueOf(offer.get("expires_at")));

            if (Instant.now().toEpochMilli() >= expiresAt) {

                String riderId = String.valueOf(offer.get("rider_id"));

                expireOffer(offerId, riderId);

                String orderId = String.valueOf(offer.get("order_id"));
                dispatchNext(orderId);
            }
        }
    }

    private void expireOffer(String offerId, String riderId) {

        Map<Object, Object> offer =
                redis.opsForHash().entries("offer:" + offerId);

        if (offer.isEmpty()) {
            return;
        }

        String orderId = String.valueOf(offer.get("order_id"));

        redis.opsForHash().put("offer:" + offerId, "status", "EXPIRED");
        redis.opsForSet().remove("rider:offers:" + riderId, offerId);
        redis.opsForSet().remove("dispatch:active_offers", offerId);
        redis.opsForValue().set(
                "dispatch:status:" + orderId, "OFFER_EXPIRED");
    }

    private int getInt(String key) {
        String value = redis.opsForValue().get(key);
        return value == null ? 0 : Integer.parseInt(value);
    }
    
    public void retryDispatchForReadyOrders(String riderId) {

        List<OrderEntity> readyOrders =
                orders.findAll().stream()
                        .filter(order ->
                                order.getStatus() == OrderStatus.READY
                                && order.getRiderId() == null)
                        .toList();

        for (OrderEntity order : readyOrders) {

            redis.opsForSet().remove(
                    "dispatch:tried:" + order.getId(),
                    riderId
            );

            dispatchNext(order.getId());
        }
    }
    
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleOrderReady(OrderReadyEvent event) {
        dispatchNext(event.orderId());
    }
}
