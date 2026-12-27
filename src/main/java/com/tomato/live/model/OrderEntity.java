package com.tomato.live.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name="orders", indexes=@Index(name="idx_order_status", columnList="status"))
public class OrderEntity {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private String id;
    @Column(nullable=false) private String customerId;
    @Column(nullable=false) private String restaurantId;
    @Column(nullable=false, precision=12, scale=2) private BigDecimal total;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private OrderStatus status = OrderStatus.PLACED;
    private String riderId;
    private boolean paid;
    private Instant createdAt = Instant.now();
    @Version private long version;
    public String getId(){return id;} public String getCustomerId(){return customerId;}
    public void setCustomerId(String v){customerId=v;} public String getRestaurantId(){return restaurantId;}
    public void setRestaurantId(String v){restaurantId=v;} public BigDecimal getTotal(){return total;}
    public void setTotal(BigDecimal v){total=v;} public OrderStatus getStatus(){return status;}
    public void setStatus(OrderStatus v){status=v;} public String getRiderId(){return riderId;}
    public void setRiderId(String v){riderId=v;} public boolean isPaid(){return paid;}
    public void setPaid(boolean v){paid=v;} public Instant getCreatedAt(){return createdAt;}
}
