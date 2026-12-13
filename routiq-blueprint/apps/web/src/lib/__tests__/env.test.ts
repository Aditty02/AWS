import { describe, expect, it } from "@jest/globals";
import { getPublicEnv, isAllowedKiitEmail, isFirebaseClientConfigured } from "@/lib/env";
import {
  buildStompConnectFrame,
  buildStompSubscribeFrame,
  hasSequenceGap,
  parseStompMessageFrames,
} from "@/lib/realtime/client";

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

  it("allows only @kiit.ac.in student emails", () => {
    expect(isAllowedKiitEmail("25051606@kiit.ac.in")).toBe(true);
    expect(isAllowedKiitEmail("25051606@KIIT.AC.IN")).toBe(true);
    expect(isAllowedKiitEmail("student@gmail.com")).toBe(false);
    expect(isAllowedKiitEmail("student@sub.kiit.ac.in")).toBe(false);
    expect(isAllowedKiitEmail("student@evil-kiit.ac.in")).toBe(false);
  });
});

describe("STOMP realtime client helpers", () => {
  it("flags sequence gaps after reconnect or dropped WebSocket events", () => {
    expect(hasSequenceGap(null, 1)).toBe(false);
    expect(hasSequenceGap(4, 5)).toBe(false);
    expect(hasSequenceGap(4, 6)).toBe(true);
  });

  it("builds STOMP connect/subscribe frames and parses message frames", () => {
    expect(buildStompConnectFrame("tok-1")).toContain("Authorization:Bearer tok-1");
    expect(buildStompSubscribeFrame("sub-1", "/topic/groups/g1")).toContain("destination:/topic/groups/g1");

    const parsed = parseStompMessageFrames('CONNECTED\nversion:1.2\n\n\0MESSAGE\ndestination:/topic/groups/g1\n\n{"sequence":1}\0');
    expect(parsed).toHaveLength(2);
    expect(parsed[0].command).toBe("CONNECTED");
    expect(parsed[1].command).toBe("MESSAGE");
    expect(parsed[1].body).toBe('{"sequence":1}');
  });
});
