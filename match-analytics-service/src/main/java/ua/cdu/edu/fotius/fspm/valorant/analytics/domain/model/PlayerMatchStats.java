package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;

public record PlayerMatchStats(
        String playerId,
        int kills,
        int deaths,
        int assists,
        int combatScore,
        boolean isAfk,
        int deltaRR,
        String tierStatus
) {
    public PlayerMatchStats {
        if (playerId == null || playerId.isBlank()) {
            throw new DomainException("INVALID_PLAYER_ID", "Player ID must not be blank");
        }
        if (kills < 0 || deaths < 0 || assists < 0 || combatScore < 0) {
            throw new DomainException("INVALID_STATS", "Match statistics cannot be negative");
        }
    }
}