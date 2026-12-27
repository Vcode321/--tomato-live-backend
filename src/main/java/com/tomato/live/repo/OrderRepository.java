package com.tomato.live.repo;
import com.tomato.live.model.OrderEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface OrderRepository extends JpaRepository<OrderEntity,String> {}
