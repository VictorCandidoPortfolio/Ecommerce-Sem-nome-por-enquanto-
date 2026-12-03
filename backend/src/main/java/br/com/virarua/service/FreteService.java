package br.com.virarua.service;

import br.com.virarua.dto.FreteDto.Freight;
import br.com.virarua.entity.RegraFrete;
import br.com.virarua.repository.RegraFreteRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

import static br.com.virarua.exception.ApiException.bad;
import static br.com.virarua.service.OrderAmounts.ZERO;

@Service
public class FreteService {
    private final RegraFreteRepository rules;

    FreteService(RegraFreteRepository rules) {
        this.rules = rules;
    }

    public Freight freight(String cep, String city, String uf, String district, BigDecimal subtotal) {
        if (!cep.matches("[0-9]{5}-?[0-9]{3}")) throw bad("Informe um CEP de oito dígitos.");
        RegraFrete rule = rules.findBestMatch(city.strip(), uf, district == null ? "" : district.strip(), cep.replace("-", ""))
            .orElseThrow(() -> bad("O endereço informado está fora da área de entrega."));
        BigDecimal minimum = rule.getMinimoFreteGratis();
        BigDecimal charge = minimum != null && subtotal.compareTo(minimum) >= 0 ? ZERO : rule.getValor();
        return new Freight(rule.getId(), charge, rule.getPrazoDias());
    }
}
