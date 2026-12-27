package com.tomato.live.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.model.OrderEntity;
import com.tomato.live.model.PaymentEvent;
import com.tomato.live.model.OrderStatus;
import com.tomato.live.repo.OrderRepository;
import com.tomato.live.repo.PaymentEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;

@RestController
public class PaymentWebhookController {
 private final OrderRepository orders; private final PaymentEventRepository events; private final ObjectMapper mapper;
 @Value("${app.webhook-secret}") private String secret;
 public PaymentWebhookController(OrderRepository o,PaymentEventRepository e,ObjectMapper m){orders=o;events=e;mapper=m;}
 @PostMapping("/api/payments/webhook")
 public ResponseEntity<?> webhook(@RequestHeader("X-Signature") String header,@RequestBody byte[] raw) throws Exception {
  String t=part(header,"t="); String sig=part(header,"v1=");
  long ts=Long.parseLong(t); if(Math.abs(Instant.now().getEpochSecond()-ts)>300) return ResponseEntity.status(401).body(Map.of("error","stale_signature"));
  Mac mac=Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
  String expected=HexFormat.of().formatHex(mac.doFinal((t+"."+new String(raw,StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8)));
  if(!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),sig.getBytes(StandardCharsets.UTF_8))) return ResponseEntity.status(401).body(Map.of("error","invalid_signature"));
  JsonNode body=mapper.readTree(raw); String eventId=body.path("id").asText(); String orderId=body.path("data").path("order_id").asText();
  if(events.existsById(eventId)) return ResponseEntity.ok(Map.of("received",true,"duplicate",true));
  OrderEntity order=orders.findById(orderId).orElseThrow(); order.setPaid(true);
  if(order.getStatus()==OrderStatus.PLACED) order.setStatus(OrderStatus.ACCEPTED);
  orders.save(order); events.save(new PaymentEvent(eventId,body.path("type").asText(),orderId));
  return ResponseEntity.ok(Map.of("received",true));
 }
 private String part(String h,String prefix){for(String p:h.split(",")){p=p.trim();if(p.startsWith(prefix))return p.substring(prefix.length());}throw new IllegalArgumentException("Malformed signature header");}
}
