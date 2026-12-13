import { describe, expect, it } from "@jest/globals";
import { getPublicEnv, isFirebaseClientConfigured } from "@/lib/env";
import { hasSequenceGap } from "@/lib/realtime/client";

describe("getPublicEnv", () => {
  it("falls back to default API URL and strips trailing slash", () => {
    const env = getPublicEnv({ NEXT_PUBLIC_API_BASE_URL: "http://localhost:8080/api/v1/" });
    expect(env.apiBaseUrl).toBe("http://localhost:8080/api/v1");
    expect(isFirebaseClientConfigured(env)).toBe(false);
  });

  it("detects configured Firebase client environment", () => {
    const env = getPublicEnv({
      NEXT_PUBLIC_FIREBASE_API_KEY: "key",
      NEXT_PUBLIC_FIREBASE_AUTH_DOMAIN: "routiq.firebaseapp.com",
      NEXT_PUBLIC_FIREBASE_PROJECT_ID: "routiq-dev",
    });
    expect(isFirebaseClientConfigured(env)).toBe(true);
  });
});

describe("hasSequenceGap", () => {
  it("flags gaps after reconnect or dropped WebSocket events", () => {
    expect(hasSequenceGap(null, 1)).toBe(false);
    expect(hasSequenceGap(4, 5)).toBe(false);
    expect(hasSequenceGap(4, 6)).toBe(true);
  });
});
