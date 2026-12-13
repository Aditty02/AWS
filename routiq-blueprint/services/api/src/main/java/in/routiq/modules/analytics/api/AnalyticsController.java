package in.routiq.modules.analytics.api;

import in.routiq.modules.analytics.application.AnalyticsService;
import in.routiq.modules.analytics.domain.GreenScoreCalculator;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Privacy-filtered demand heatmap and Green score estimate endpoints.
 */
@RestController
@RequestMapping("/api/v1")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/demand/heatmap")
    public AnalyticsService.HeatmapResponse getDemandHeatmap() {
        return analyticsService.getDemandHeatmap();
    }

    @GetMapping("/me/green-score")
    public GreenScoreCalculator.GreenScoreEstimate getMyGreenScore(
        @AuthenticationPrincipal AuthenticatedStudent principal
    ) {
        return analyticsService.getMyGreenScore(principal);
    }

    @GetMapping("/analytics/campus-green-score")
    public GreenScoreCalculator.GreenScoreEstimate getCampusGreenScore() {
        return analyticsService.getCampusGreenScore();
    }
}
