package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import java.util.UUID;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;

public class Match {
    private final String id;
    private final String rosterId;
    private final String mapName;
    private final String result;
    private final int roundMargin;
    private final PlayerMatchStats playerStats;

    private Match(String id, String rosterId, String mapName, String result, int roundMargin, PlayerMatchStats playerStats) {
        this.id = id;
        this.rosterId = rosterId;
        this.mapName = mapName;
        this.result = result;
        this.roundMargin = roundMargin;
        this.playerStats = playerStats;
    }

    public static Match create(
            String rosterId,
            String mapName,
            boolean isWin,
            int roundMargin,
            PlayerMatchStats playerStats
    ) {
        if (rosterId == null || rosterId.isBlank()) {
            throw new DomainException("INVALID_ROSTER_ID", "Roster ID must not be blank");
        }
        if (mapName == null || mapName.isBlank()) {
            throw new DomainException("INVALID_MAP_NAME", "Map name must not be blank");
        }
        if (roundMargin < 0) {
            throw new DomainException("INVALID_ROUND_MARGIN", "Round margin cannot be negative");
        }
        String matchId = UUID.randomUUID().toString();
        String result = isWin ? "WIN" : "LOSS";
        return new Match(matchId, rosterId, mapName, result, roundMargin, playerStats);
    }

    public String getId() { return id; }
    public String getRosterId() { return rosterId; }
    public String getMapName() { return mapName; }
    public String getResult() { return result; }
    public int getRoundMargin() { return roundMargin; }
    public PlayerMatchStats getPlayerStats() { return playerStats; }
}