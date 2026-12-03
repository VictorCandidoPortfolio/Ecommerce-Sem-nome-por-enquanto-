package br.com.virarua.security;

import br.com.virarua.model.Actor;

import static br.com.virarua.exception.ApiException.forbidden;

public final class Access {
    private Access() {}

    public static long customer(Actor actor) {
        if (actor.clienteId() == null) throw forbidden("Esta ação exige uma conta de cliente.");
        return actor.clienteId();
    }

    public static void require(Actor actor, String permission) {
        if (!actor.permissoes().contains(permission)) throw forbidden("Sua conta não tem permissão para esta ação.");
    }
}
