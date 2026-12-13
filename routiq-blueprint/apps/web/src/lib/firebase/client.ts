"use client";

import { getApps, initializeApp, type FirebaseApp } from "firebase/app";
import { getAuth, type Auth } from "firebase/auth";
import { getPublicEnv, isFirebaseClientConfigured } from "@/lib/env";

let cachedApp: FirebaseApp | null = null;

/**
 * Browser-only Firebase client initializer.
 * Backend independently verifies Firebase ID tokens with Firebase Admin SDK.
 */
export function getFirebaseClientAuth(): Auth | null {
  const env = getPublicEnv();
  if (!isFirebaseClientConfigured(env)) {
    return null;
  }
  if (!cachedApp) {
    cachedApp = getApps()[0] ?? initializeApp(env.firebase);
  }
  return getAuth(cachedApp);
}
