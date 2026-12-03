package br.com.virarua.security;

import br.com.virarua.model.Actor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.AbstractOAuth2TokenAuthenticationToken;

import java.util.Map;

public final class JwtSessionAuthentication extends AbstractOAuth2TokenAuthenticationToken<Jwt> {
    JwtSessionAuthentication(Jwt jwt, Actor actor) {
        super(jwt, actor, null, actor.permissoes().stream().map(SimpleGrantedAuthority::new).toList());
        setAuthenticated(true);
    }

    @Override
    public String getName() {
        return getToken().getSubject();
    }

    @Override
    public Map<String, Object> getTokenAttributes() {
        return getToken().getClaims();
    }
}
