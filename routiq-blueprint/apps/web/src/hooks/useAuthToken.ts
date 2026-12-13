"use client";

import { onAuthStateChanged, type User } from "firebase/auth";
import { useEffect, useState } from "react";
import { getFirebaseClientAuth } from "@/lib/firebase/client";

export interface AuthSessionState {
  ready: boolean;
  user: User | null;
  token: string | null;
}

export function useAuthToken(): AuthSessionState {
  const [state, setState] = useState<AuthSessionState>(() => ({
    ready: getFirebaseClientAuth() === null,
    user: null,
    token: null,
  }));

  useEffect(() => {
    const auth = getFirebaseClientAuth();
    if (!auth) {
      return;
    }

    const unsubscribe = onAuthStateChanged(auth, async (user) => {
      if (!user) {
        setState({ ready: true, user: null, token: null });
        return;
      }
      const token = await user.getIdToken();
      setState({ ready: true, user, token });
    });

    return () => unsubscribe();
  }, []);

  return state;
}
