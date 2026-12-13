package in.routiq.modules.matching.api;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.matching.application.MatchingService;
import in.routiq.modules.matching.domain.MatchProposalRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Deterministic matching search and proposal accept/decline endpoints.
 */
@RestController
@RequestMapping("/api/v1")
public class MatchingController {

    private final MatchingService matchingService;

    public MatchingController(MatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @PostMapping("/ride-offers/{offerId}/match-search")
    public List<MatchProposalRecord> searchMatches(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID offerId,
        @RequestParam(defaultValue = "3000") double radiusMeters
    ) {
        return matchingService.searchAndPropose(principal, offerId, radiusMeters);
    }

    @GetMapping("/match-proposals/mine")
    public List<MatchProposalRecord> listMyProposals(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return matchingService.listMyProposals(principal);
    }

    @GetMapping("/match-proposals/{proposalId}")
    public MatchProposalRecord getProposal(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID proposalId
    ) {
        return matchingService.getProposal(principal, proposalId);
    }

    @PostMapping("/match-proposals/{proposalId}/accept")
    public MatchProposalRecord acceptProposal(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID proposalId,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return matchingService.acceptProposal(principal, proposalId, idempotencyKey);
    }

    @PostMapping("/match-proposals/{proposalId}/decline")
    public MatchProposalRecord declineProposal(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID proposalId
    ) {
        return matchingService.declineProposal(principal, proposalId);
    }
}
