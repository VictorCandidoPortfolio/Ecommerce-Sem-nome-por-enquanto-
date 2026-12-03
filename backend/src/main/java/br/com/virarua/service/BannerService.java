package br.com.virarua.service;

import br.com.virarua.dto.BannerDto.Banner;
import br.com.virarua.dto.BannerDto.BannerInput;
import br.com.virarua.model.Actor;
import br.com.virarua.repository.BannerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static br.com.virarua.exception.ApiException.missing;

@Service
@Transactional(readOnly = true)
public class BannerService {
    private final BannerRepository banners;
    private final AuditoriaService audit;

    BannerService(BannerRepository banners, AuditoriaService audit) {
        this.banners = banners;
        this.audit = audit;
    }

    public Banner banner() {
        return bannerDto(banners.findById(1L).orElseThrow(() -> missing("Registro não encontrado.")));
    }

    private Banner bannerDto(br.com.virarua.entity.Banner banner) {
        return new Banner(banner.getTitulo(), banner.getObjetoKey(), banner.isAtivo());
    }

    @Transactional
    public void updateBanner(Actor actor, BannerInput input) {
        var banner = banners.findById(1L).orElseThrow(() -> missing("Registro não encontrado."));
        var before = bannerDto(banner);
        banner.setTitulo(input.titulo());
        banner.setObjetoKey(input.imagem());
        banner.setAtivo(input.ativo());
        audit.record(actor.id(), "EDITAR", "banner", 1, before, input, null);
    }
}
