import { getPublicEnv } from "@/lib/env";

/**
 * Public URL-restricted Mapbox GL JS configuration.
 * Routing/Matrix calculations happen server-side via the Spring Boot RoutingProvider.
 */
export function getMapboxPublicToken(): string {
  return getPublicEnv().mapboxPublicToken;
}
