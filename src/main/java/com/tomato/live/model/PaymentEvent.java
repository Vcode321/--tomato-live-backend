package com.tomato.live.model;
import jakarta.persistence.*;
import java.time.Instant;
@Entity @Table(name="payment_events")
public class PaymentEvent {
 @Id private String id; private String eventType; private String orderId; private Instant receivedAt=Instant.now();
 protected PaymentEvent(){} public PaymentEvent(String id,String type,String orderId){this.id=id;this.eventType=type;this.orderId=orderId;}
}
