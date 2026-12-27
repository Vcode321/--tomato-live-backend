package com.tomato.live.controller;

import com.tomato.live.model.*;
import com.tomato.live.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.math.BigDecimal;
import java.util.Map;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@SecurityRequirement(name = "bearerAuth")
@RestController @RequestMapping("/api")
public class OrderController {
 private final OrderService service;
 public OrderController(OrderService service){this.service=service;}
 public record CreateOrder(@NotBlank String customer_id,@NotBlank String restaurant_id,@NotNull @DecimalMin("0.01") BigDecimal total){}
 public record StatusRequest(@NotNull OrderStatus status){}
 @PostMapping("/orders") public Map<String,Object> create(@RequestHeader(value="Idempotency-Key",required=false) String key,@Valid @RequestBody CreateOrder r){
  return service.asMap(service.create(key,r.customer_id(),r.restaurant_id(),r.total()));
 }
 @GetMapping("/orders/{id}") public Map<String,Object> get(@PathVariable String id){return service.asMap(service.get(id));}
 @PostMapping("/orders/{id}/status") public Map<String,Object> status(@PathVariable String id,@Valid @RequestBody StatusRequest r){return service.asMap(service.updateStatus(id,r.status()));}
 @GetMapping(value="/orders/{id}/track",produces=MediaType.TEXT_EVENT_STREAM_VALUE)
 public SseEmitter track(@PathVariable String id){
  service.get(id); SseEmitter emitter=new SseEmitter(0L);
  try { emitter.send(SseEmitter.event().name("order").data(service.asMap(service.get(id)))); }
  catch(Exception e){emitter.completeWithError(e);}
  return emitter;
 }
}
