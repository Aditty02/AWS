package in.routiq.modules.analytics.application;

import in.routiq.common.EphemeralCacheStore;
import in.routiq.config.RoutiqProperties;
import in.routiq.modules.analytics.domain.GreenScoreCalculator;
import in.routiq.modules.analytics.infrastructure.AnalyticsRepository;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for privacy-filtered demand heatmaps and estimated Green scores.
 */
@Service
public class AnalyticsService {

    private final StudentAccountService studentAccountService;
    private final AnalyticsRepository analyticsRepository;
    private final RoutiqProperties properties;
    private final EphemeralCacheStore cacheStore;

    public AnalyticsService(
        StudentAccountService studentAccountService,
        AnalyticsRepository analyticsRepository,
        RoutiqProperties properties,
        EphemeralCacheStore cacheStore
    ) {
        this.studentAccountService = studentAccountService;
        this.analyticsRepository = analyticsRepository;
        this.properties = properties;
        this.cacheStore = cacheStore;
    }

    @Transactional(readOnly = true)
    public HeatmapResponse getDemandHeatmap() {
        int minCount = properties.analytics().heatmapMinBucketCount();
        String cacheKey = "min-" + minCount;
        var cached = cacheStore.get("heatmap", cacheKey, HeatmapResponse.class);
        if (cached.isPresent()) {
            return cached.get();
        }
        List<AnalyticsRepository.DemandBucketRow> buckets = analyticsRepository.findDemandHeatmapBuckets(minCount);
        HeatmapResponse response = new HeatmapResponse(minCount, buckets);
        cacheStore.put(
            "heatmap",
            cacheKey,
            response,
            Duration.ofSeconds(properties.integrations().cache().heatmapTtlSeconds())
        );
        return response;
    }

    @Transactional(readOnly = true)
    public GreenScoreCalculator.GreenScoreEstimate getMyGreenScore(AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        var stats = analyticsRepository.findStudentCompletedStats(student.id());
        return GreenScoreCalculator.calculate(
            stats.totalDistanceMeters(),
            stats.completedTrips(),
            properties.analytics().fuelSavedLitersPerKmAssumption()
        );
    }

    @Transactional(readOnly = true)
    public GreenScoreCalculator.GreenScoreEstimate getCampusGreenScore() {
        var stats = analyticsRepository.findCampusCompletedStats();
        return GreenScoreCalculator.calculate(
            stats.totalDistanceMeters(),
            stats.completedTrips(),
            properties.analytics().fuelSavedLitersPerKmAssumption()
        );
    }

    /**
     * Aggregated demand heatmap tiles suppressing sparse cells below {@code minBucketThreshold}.
     */
    public record HeatmapResponse(
        int minBucketThreshold,
        List<AnalyticsRepository.DemandBucketRow> buckets
    ) {
    }
}
