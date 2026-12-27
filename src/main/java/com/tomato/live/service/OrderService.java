
package com.tomato.live.service;

import com.tomato.live.model.OrderEntity;
import com.tomato.live.model.OrderStatus;
import com.tomato.live.repo.OrderRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class OrderService {

    private final OrderRepository orders;
    private final StringRedisTemplate redis;
    private final ApplicationEventPublisher eventPublisher;

    public OrderService(
            OrderRepository orders,
            StringRedisTemplate redis,
            ApplicationEventPublisher eventPublisher) {
        this.orders = orders;
        this.redis = redis;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public OrderEntity create(
            String key,
            String customer,
            String restaurant,
            BigDecimal total) {

        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException(
                    "Idempotency-Key header is required");
        }

        if (customer == null || customer.isBlank()
                || restaurant == null || restaurant.isBlank()
                || total == null || total.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Invalid order details");
        }

        String redisKey = "idempotency:order:" + key.trim();

        String existingId = redis.opsForValue().get(redisKey);

        if (existingId != null) {
            return orders.findById(existingId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Existing idempotent order not found"));
        }

        OrderEntity order = new OrderEntity();
        order.setCustomerId(customer);
        order.setRestaurantId(restaurant);
        order.setTotal(total);
        order.setStatus(OrderStatus.PLACED);
        order.setPaid(false);

        order = orders.saveAndFlush(order);

        redis.opsForValue().set(
                redisKey,
                order.getId(),
                24,
                TimeUnit.HOURS
        );

        return order;
    }

    public OrderEntity get(String id) {
        return orders.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Order not found: " + id));
    }

    @Transactional
    public OrderEntity updateStatus(String id, OrderStatus next) {

        if (next == null) {
            throw new IllegalArgumentException("Status is required");
        }

        OrderEntity order = get(id);
        OrderStatus current = order.getStatus();

        boolean allowed = switch (current) {
            case PLACED ->
                    next == OrderStatus.ACCEPTED
                    || next == OrderStatus.CANCELLED;

            case ACCEPTED ->
                    next == OrderStatus.READY
                    || next == OrderStatus.CANCELLED;

            case READY ->
                    next == OrderStatus.PICKED_UP;

            case PICKED_UP ->
                    next == OrderStatus.DELIVERED;

            default -> false;
        };

        if (!allowed) {
            throw new IllegalStateException(
                    "Invalid order status transition: "
                    + current + " -> " + next);
        }

        if (next == OrderStatus.ACCEPTED && !order.isPaid()) {
            throw new IllegalStateException(
                    "Payment must be successful before acceptance");
        }

        order.setStatus(next);
        OrderEntity savedOrder = orders.saveAndFlush(order);

        if (next == OrderStatus.READY) {
            eventPublisher.publishEvent(
                    new OrderReadyEvent(savedOrder.getId()));
        }

        return savedOrder;
    }

    public Map<String, Object> asMap(OrderEntity order) {

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("id", order.getId());
        result.put("status", order.getStatus());
        result.put("total", order.getTotal());
        result.put("rider_id", order.getRiderId());

        return result;
    }
}
