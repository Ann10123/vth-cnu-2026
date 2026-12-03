package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import io.micronaut.http.client.exceptions.HttpClientResponseException;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.PlayerMatchStats;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RankCalculatorClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RosterServiceClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.persistence.JdbiMatchRepository;

@Singleton
public class MatchApplicationService {

    private static final Logger log = LoggerFactory.getLogger(MatchApplicationService.class);

    private final JdbiMatchRepository matchRepository;
    private final RankCalculatorClient rankClient;
    private final RosterServiceClient rosterClient;

    @Inject
    public MatchApplicationService(
            JdbiMatchRepository matchRepository,
            RankCalculatorClient rankClient,
            RosterServiceClient rosterClient
    ) {
        this.matchRepository = matchRepository;
        this.rankClient = rankClient;
        this.rosterClient = rosterClient;
    }

    public record SubmitMatchCommand(
            String rosterId,
            String playerId,
            String mapName,
            boolean isWin,
            int roundMargin,
            int kills,
            int deaths,
            int assists,
            int combatScore,
            boolean isAfk,
            String bearerToken
    ) {}

    public record SubmitMatchResult(String matchId, int deltaRR, String tierStatus) {}

    public SubmitMatchResult submitMatch(SubmitMatchCommand cmd) {
        // 1. Check roster status (fail-fast)
        verifyRosterIsLocked(cmd.rosterId(), cmd.bearerToken());

        // 2. Calculate rating
        var rankRes = rankClient.calculateRating(new RankCalculatorClient.RankCalculationRequest(
                cmd.isWin(), cmd.roundMargin(), cmd.kills(),
                cmd.deaths(), cmd.assists(), cmd.combatScore(), cmd.isAfk()
        ));
        log.info("Rank calculated: deltaRR={}, tierStatus={}", rankRes.deltaRR(), rankRes.tierStatus());

        // 3. Build domain entity (validates invariants)
        var stats = new PlayerMatchStats(
                cmd.playerId(), cmd.kills(), cmd.deaths(), cmd.assists(),
                cmd.combatScore(), cmd.isAfk(), rankRes.deltaRR(), rankRes.tierStatus()
        );
        Match match = Match.create(cmd.rosterId(), cmd.mapName(), cmd.isWin(), cmd.roundMargin(), stats);

        // 4. Archive roster FIRST (outside DB transaction)
        archiveRoster(cmd.rosterId(), cmd.bearerToken());

        // 5. Persist match in DB transaction with compensation on failure
        try {
            matchRepository.save(match);
        } catch (Exception e) {
            try {
                rosterClient.unarchiveRoster(cmd.rosterId(), cmd.bearerToken());
                log.info("Compensated: roster {} unarchived", cmd.rosterId());
            } catch (Exception ignored) {
                log.warn("Compensation failed for roster {}: {}", cmd.rosterId(), ignored.getMessage());
            }
            throw new RuntimeException("Failed to persist match: " + e.getMessage(), e);
        }

        log.info("Match recorded: matchId={}", match.getId());
        return new SubmitMatchResult(match.getId(), rankRes.deltaRR(), rankRes.tierStatus());
    }

    public List<JdbiMatchRepository.MatchHistoryRecord> getPlayerHistory(String playerId) {
        return matchRepository.findHistoryByPlayerId(playerId);
    }

    private void verifyRosterIsLocked(String rosterId, String token) {
        try {
            var roster = rosterClient.getRoster(rosterId, token);
            if ("ARCHIVED".equals(roster.status())) {
                throw new DomainException("ROSTER_ALREADY_ARCHIVED", "Match already submitted for roster " + rosterId);
            }
            if (!"LOCKED".equals(roster.status())) {
                throw new DomainException("ROSTER_NOT_LOCKED", "Roster must be LOCKED before match submission (current status: " + roster.status() + ")");
            }
        } catch (DomainException e) {
            throw e;
        } catch (HttpClientResponseException e) {
            if (e.getStatus().getCode() == 404) {
                throw new DomainException("ROSTER_NOT_FOUND", "Roster not found for roster " + rosterId);
            }
            throw new DomainException("ROSTER_VERIFICATION_FAILED", "Could not verify roster status for roster " + rosterId + ": " + e.getMessage());
        } catch (Exception e) {
            throw new DomainException("ROSTER_VERIFICATION_FAILED", "Could not verify roster status for roster " + rosterId + ": " + e.getMessage());
        }
    }

    private void archiveRoster(String rosterId, String token) {
        try {
            rosterClient.archiveRoster(rosterId, token);
            log.info("Roster {} archived", rosterId);
        } catch (HttpClientResponseException e) {
            if (e.getStatus().getCode() == 409) {
                throw new DomainException("ROSTER_ALREADY_ARCHIVED", "Match already submitted for roster " + rosterId);
            }
            throw new DomainException("ROSTER_ARCHIVE_FAILED", "Failed to archive roster " + rosterId + ": " + e.getMessage());
        } catch (Exception e) {
            throw new DomainException("ROSTER_ARCHIVE_FAILED", "Failed to archive roster " + rosterId + ": " + e.getMessage());
        }
    }
}