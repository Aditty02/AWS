export interface PublicEnv {
  apiBaseUrl: string;
  firebase: {
    apiKey: string;
    authDomain: string;
    projectId: string;
  };
  mapboxPublicToken: string;
}

const DEFAULT_API_BASE_URL = "http://localhost:8080/api/v1";
export const ALLOWED_UNIVERSITY_DOMAIN = "kiit.ac.in";

/**
 * Reads only NEXT_PUBLIC_* values safe for browser bundles.
 * Never read server secrets (Firebase Admin credentials, Mapbox secret tokens) here.
 */
export function getPublicEnv(source: Record<string, string | undefined> = process.env): PublicEnv {
  const rawBaseUrl = source.NEXT_PUBLIC_API_BASE_URL?.trim() || DEFAULT_API_BASE_URL;
  return {
    apiBaseUrl: rawBaseUrl.replace(/\/+$/, ""),
    firebase: {
      apiKey: source.NEXT_PUBLIC_FIREBASE_API_KEY?.trim() || "",
      authDomain: source.NEXT_PUBLIC_FIREBASE_AUTH_DOMAIN?.trim() || "",
      projectId: source.NEXT_PUBLIC_FIREBASE_PROJECT_ID?.trim() || "",
    },
    mapboxPublicToken: source.NEXT_PUBLIC_MAPBOX_PUBLIC_TOKEN?.trim() || "",
  };
}

export function isFirebaseClientConfigured(env: PublicEnv = getPublicEnv()): boolean {
  return Boolean(env.firebase.apiKey && env.firebase.authDomain && env.firebase.projectId);
}

/**
 * Client UX check for @kiit.ac.in emails; backend independently enforces the allowlist.
 */
export function isAllowedKiitEmail(email: string): boolean {
  const trimmed = email.trim().toLowerCase();
  const atIndex = trimmed.lastIndexOf("@");
  if (atIndex <= 0 || atIndex === trimmed.length - 1) {
    return false;
  }
  const localPart = trimmed.slice(0, atIndex);
  const domain = trimmed.slice(atIndex + 1);
  return !localPart.includes(" ") && domain === ALLOWED_UNIVERSITY_DOMAIN;
}
