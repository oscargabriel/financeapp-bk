package com.oscargabriel.financeapp.core.domain.model;

/**
 * El perfil que dejo una sentencia que lo guarda, y el chat de Telegram que desvinculo (FIN-148).
 * {@code unlinkedChatId} es nulo si no habia un chat vinculado que limpiar. No va en {@link UserProfile}:
 * el id del chat no sale nunca en la respuesta.
 */
public record SavedProfile(UserProfile profile, Long unlinkedChatId) {
}
