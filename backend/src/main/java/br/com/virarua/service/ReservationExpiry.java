package br.com.virarua.service;

import br.com.virarua.repository.PedidoRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Component
class ReservationExpiry {
    private final PedidoRepository repository;
    private final PedidoService orders;

    ReservationExpiry(PedidoRepository repository, PedidoService orders) {
        this.repository = repository;
        this.orders = orders;
    }

    @Scheduled(fixedDelay = 15000)
    void release() {
        for (long id : repository.findExpiredOrderIds(LocalDateTime.now(ZoneOffset.UTC))) {
            orders.expire(id);
        }
    }
}
