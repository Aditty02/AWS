package in.routiq.common;

import java.time.Instant;

/**
 * Standard error payload returned across API endpoints.
 */
public record ApiError(
    String code,
    String message,
    String correlationId,
    Instant timestamp
) {
}
