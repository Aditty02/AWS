import { getPublicEnv } from "@/lib/env";
import type {
  GroupPreference,
  HealthResponse,
  NearbyOfferCandidate,
  PickupPoint,
  RideOffer,
  RideRequest,
  RouteEstimate,
  StudentMe,
  StudentPreferences,
  Vehicle,
} from "@/types/api";

export class ApiClientError extends Error {
  constructor(
    public readonly status: number,
    public readonly code: string,
    message: string
  ) {
    super(message);
    this.name = "ApiClientError";
  }
}

export interface RequestOptions {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  token?: string;
  idempotencyKey?: string;
  body?: unknown;
  signal?: AbortSignal;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { apiBaseUrl } = getPublicEnv();
  const normalizedPath = path.startsWith("/") ? path : `/${path}`;
  const headers: Record<string, string> = {
    Accept: "application/json",
  };

  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  if (options.token) {
    headers.Authorization = `Bearer ${options.token}`;
  }
  if (options.idempotencyKey) {
    headers["Idempotency-Key"] = options.idempotencyKey;
  }

  const response = await fetch(`${apiBaseUrl}${normalizedPath}`, {
    method: options.method ?? "GET",
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    signal: options.signal,
    cache: "no-store",
  });

  if (!response.ok) {
    let code = "HTTP_ERROR";
    let message = `Request failed with status ${response.status}`;
    try {
      const parsed = (await response.json()) as { code?: string; message?: string };
      if (parsed.code) code = parsed.code;
      if (parsed.message) message = parsed.message;
    } catch {
      // Ignore non-JSON error payloads.
    }
    throw new ApiClientError(response.status, code, message);
  }

  return (await response.json()) as T;
}

export function fetchBackendHealth(signal?: AbortSignal): Promise<HealthResponse> {
  return apiRequest<HealthResponse>("/health", { signal });
}

export function fetchMe(token: string): Promise<StudentMe> {
  return apiRequest<StudentMe>("/me", { token });
}

export function updateMyProfile(
  token: string,
  payload: { displayName?: string; avatarRef?: string; acceptTerms?: boolean }
): Promise<StudentMe> {
  return apiRequest<StudentMe>("/me/profile", { method: "PATCH", token, body: payload });
}

export function fetchMyPreferences(token: string): Promise<StudentPreferences> {
  return apiRequest<StudentPreferences>("/me/preferences", { token });
}

export function updateMyPreferences(
  token: string,
  payload: { genderOptional?: string; groupPreference: GroupPreference; privacyFlagsJson?: string }
): Promise<StudentPreferences> {
  return apiRequest<StudentPreferences>("/me/preferences", { method: "PUT", token, body: payload });
}

export function fetchMyVehicles(token: string): Promise<Vehicle[]> {
  return apiRequest<Vehicle[]>("/me/vehicles", { token });
}

export function registerVehicle(
  token: string,
  payload: {
    vehicleType: "CAR" | "TWO_WHEELER";
    makeModel?: string;
    color: string;
    registrationLast4?: string;
    seatCapacity: number;
  }
): Promise<Vehicle> {
  return apiRequest<Vehicle>("/me/vehicles", { method: "POST", token, body: payload });
}

export function fetchPickupPointsNear(
  token: string,
  nearLat: number,
  nearLng: number,
  radiusMeters = 5000
): Promise<PickupPoint[]> {
  const qs = new URLSearchParams({
    nearLat: String(nearLat),
    nearLng: String(nearLng),
    radiusMeters: String(radiusMeters),
  });
  return apiRequest<PickupPoint[]>(`/pickup-points?${qs.toString()}`, { token });
}

export function createRideOffer(
  token: string,
  payload: {
    vehicleId: string;
    originLat: number;
    originLng: number;
    destLat: number;
    destLng: number;
    originLabel: string;
    destinationLabel: string;
    departureStart: string;
    departureEnd: string;
    seatsTotal: number;
    maxDetourSeconds: number;
    groupPreference: GroupPreference;
  },
  idempotencyKey: string
): Promise<RideOffer> {
  return apiRequest<RideOffer>("/ride-offers", { method: "POST", token, idempotencyKey, body: payload });
}

export function fetchMyOffers(token: string): Promise<RideOffer[]> {
  return apiRequest<RideOffer[]>("/ride-offers/mine", { token });
}

export function findNearbyOffers(
  token: string,
  params: {
    originLat: number;
    originLng: number;
    destLat: number;
    destLng: number;
    windowStart: string;
    windowEnd: string;
    radiusMeters?: number;
    seatsNeeded?: number;
  }
): Promise<NearbyOfferCandidate[]> {
  const qs = new URLSearchParams({
    originLat: String(params.originLat),
    originLng: String(params.originLng),
    destLat: String(params.destLat),
    destLng: String(params.destLng),
    windowStart: params.windowStart,
    windowEnd: params.windowEnd,
    radiusMeters: String(params.radiusMeters ?? 3000),
    seatsNeeded: String(params.seatsNeeded ?? 1),
  });
  return apiRequest<NearbyOfferCandidate[]>(`/ride-offers/nearby?${qs.toString()}`, { token });
}

export function createRideRequest(
  token: string,
  payload: {
    originLat: number;
    originLng: number;
    destLat: number;
    destLng: number;
    originLabel: string;
    destinationLabel: string;
    windowStart: string;
    windowEnd: string;
    seatsNeeded: number;
    maxWalkMeters: number;
  },
  idempotencyKey: string
): Promise<RideRequest> {
  return apiRequest<RideRequest>("/ride-requests", { method: "POST", token, idempotencyKey, body: payload });
}

export function fetchMyRequests(token: string): Promise<RideRequest[]> {
  return apiRequest<RideRequest[]>("/ride-requests/mine", { token });
}

export function fetchRouteEstimate(
  token: string,
  originLat: number,
  originLng: number,
  destLat: number,
  destLng: number
): Promise<RouteEstimate> {
  const qs = new URLSearchParams({
    originLat: String(originLat),
    originLng: String(originLng),
    destLat: String(destLat),
    destLng: String(destLng),
  });
  return apiRequest<RouteEstimate>(`/routes/estimate?${qs.toString()}`, { token });
}
