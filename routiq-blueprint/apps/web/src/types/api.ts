export interface ApiError {
  code: string;
  message: string;
  correlationId: string | null;
  timestamp: string;
}

export interface HealthResponse {
  status: string;
  service: string;
  timestamp: string;
  config: {
    firebaseAuthEnabled: boolean;
    mapboxServerTokenConfigured: boolean;
    locationRetentionHours: number;
  };
}

export type GroupPreference = "MIXED" | "WOMEN_ONLY" | "MEN_ONLY";

export interface StudentMe {
  id: string;
  universityEmail: string;
  role: "STUDENT" | "ADMIN";
  status: "ACTIVE" | "SUSPENDED" | "DEACTIVATED";
  verifiedAt: string;
  termsAcceptedAt: string | null;
  displayName: string;
  avatarRef: string | null;
  groupPreference: GroupPreference;
}

export interface StudentPreferences {
  genderOptional: string | null;
  groupPreference: GroupPreference;
  privacyFlagsJson: string;
}

export interface Vehicle {
  id: string;
  vehicleType: "CAR" | "TWO_WHEELER";
  makeModel: string | null;
  color: string;
  registrationLast4: string | null;
  verificationStatus: "UNVERIFIED" | "PENDING" | "VERIFIED" | "REJECTED";
  seatCapacity: number;
  createdAt: string;
}

export interface PickupPoint {
  id: string;
  name: string;
  latitude: number;
  longitude: number;
  verificationState: string;
  source: string;
  accessNotes: string | null;
  activeHours: string | null;
  distanceMeters: number;
}

export interface RideOffer {
  id: string;
  driverStudentId: string;
  driverDisplayName: string;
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
  seatsAvailable: number;
  maxDetourSeconds: number;
  groupPreference: GroupPreference;
  status: string;
  createdAt: string;
}

export interface NearbyOfferCandidate {
  offer: RideOffer;
  originProximityMeters: number;
  destinationProximityMeters: number;
}

export interface RideRequest {
  id: string;
  riderStudentId: string;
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
  status: string;
  createdAt: string;
}

export interface RouteEstimate {
  provider: string;
  profile: string;
  distanceMeters: number;
  durationSeconds: number;
  coordinatesLngLat: [number, number][];
  payloadHash: string;
}
