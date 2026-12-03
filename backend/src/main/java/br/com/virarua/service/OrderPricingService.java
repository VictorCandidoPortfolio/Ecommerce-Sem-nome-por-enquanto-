package br.com.virarua.service;

import br.com.virarua.dto.CheckoutDto.Address;
import br.com.virarua.dto.FreteDto.Freight;
import br.com.virarua.dto.CheckoutDto.Quote;
import br.com.virarua.entity.CampanhaCupom;
import br.com.virarua.entity.CupomCliente;
import br.com.virarua.entity.Pedido;
import br.com.virarua.entity.UsoCupom;
import br.com.virarua.repository.CampanhaCupomRepository;
import br.com.virarua.repository.ClienteRepository;
import br.com.virarua.repository.CupomClienteRepository;
import br.com.virarua.repository.UsoCupomRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;

import static br.com.virarua.exception.ApiException.*;
import static br.com.virarua.service.OrderAmounts.*;

@Service
class OrderPricingService {
    record Pricing(Quote quote, Freight freight, CupomCliente coupon) {}
    private record Discount(CupomCliente coupon, BigDecimal amount) {}

    private final FreteService fretes;
    private final CampanhaCupomRepository campaigns;
    private final CupomClienteRepository coupons;
    private final ClienteRepository customers;
    private final UsoCupomRepository couponUsages;

    OrderPricingService(FreteService fretes, CampanhaCupomRepository campaigns, CupomClienteRepository coupons,
                        ClienteRepository customers, UsoCupomRepository couponUsages) {
        this.fretes = fretes;
        this.campaigns = campaigns;
        this.coupons = coupons;
        this.customers = customers;
        this.couponUsages = couponUsages;
    }

    Pricing calculate(long customer, BigDecimal subtotal, Address address, String code, boolean reserve) {
        Freight freight = fretes.freight(address.cep(), address.cidade(), address.uf(), address.bairro(), subtotal);
        Discount discount = discount(customer, code, subtotal, reserve);
        BigDecimal total = subtotal.subtract(discount.amount()).add(freight.frete());
        return new Pricing(new Quote(subtotal, discount.amount(), freight.frete(), total, freight.prazoDias()),
            freight, discount.coupon());
    }

    private Discount discount(long customerId, String code, BigDecimal subtotal, boolean reserve) {
        if (code == null || code.isBlank()) return new Discount(null, ZERO);
        String normalizedCode = code.strip().toUpperCase(Locale.ROOT);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        var result = reserve ? campaigns.lockActive(normalizedCode, now) : campaigns.findActive(normalizedCode, now);
        CampanhaCupom campaign = result.orElseThrow(() -> bad("Cupom inválido ou expirado."));
        if (subtotal.compareTo(campaign.getMinimoCompra()) < 0) {
            throw bad("O subtotal ainda não atingiu o valor mínimo do cupom.");
        }

        CupomCliente coupon = findCoupon(campaign, customerId, reserve);
        BigDecimal amount = campaign.getValor();
        if ("PERCENTUAL".equals(campaign.getTipoDesconto())) {
            amount = money(subtotal.multiply(amount).movePointLeft(2));
        }
        if (campaign.getMaxDesconto() != null) amount = amount.min(campaign.getMaxDesconto());
        return new Discount(coupon, amount.min(subtotal));
    }

    private CupomCliente findCoupon(CampanhaCupom campaign, long customerId, boolean reserve) {
        var result = reserve ? coupons.lockByCampaignAndCustomer(campaign.getId(), customerId)
            : coupons.findByCampanha_IdAndCliente_Id(campaign.getId(), customerId);
        if (result.isPresent()) {
            CupomCliente coupon = result.get();
            if (!"DISPONIVEL".equals(coupon.getStatus())) throw conflict("Este cupom já foi usado ou está reservado.");
            return coupon;
        }

        if (coupons.countByCampanha_Id(campaign.getId()) >= campaign.getLimiteDistribuicao()) throw bad("Cupom esgotado.");
        if (!reserve) return null;

        CupomCliente coupon = new CupomCliente();
        coupon.setCampanha(campaign);
        coupon.setCliente(customers.getReferenceById(customerId));
        coupon.setStatus("DISPONIVEL");
        return coupons.save(coupon);
    }

    void reserve(Pedido order, CupomCliente coupon) {
        if (coupon == null) return;
        coupon.setStatus("RESERVADO");
        UsoCupom usage = new UsoCupom();
        usage.setCupom(coupon);
        usage.setPedido(order);
        usage.setStatus("RESERVADO");
        usage.setDesconto(order.getDescontoTotal());
        couponUsages.save(usage);
    }

    void changeUsage(long orderId, String usageStatus, String couponStatus) {
        couponUsages.findByOrder(orderId).ifPresent(usage -> {
            usage.setStatus(usageStatus);
            usage.getCupom().setStatus(couponStatus);
        });
    }
}
