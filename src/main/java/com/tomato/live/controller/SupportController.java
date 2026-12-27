package com.tomato.live.controller;
import com.tomato.live.service.OrderService;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController @RequestMapping("/api/support")
public class SupportController {
 private final OrderService orders;
 public SupportController(OrderService orders){this.orders=orders;}
 @PostMapping("/ask") public Map<String,Object> ask(@RequestBody Map<String,String> req){
  String orderId=req.get("order_id"); if(orderId==null) return Map.of("answer","Please provide your order_id.");
  var o=orders.get(orderId);
  return Map.of("answer","Your order status is "+o.getStatus()+".","source","live_order_record","order_id",o.getId());
 }
}
