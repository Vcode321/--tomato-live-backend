package com.tomato.live.repo;
import com.tomato.live.model.PaymentEvent;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PaymentEventRepository extends JpaRepository<PaymentEvent,String> {}
