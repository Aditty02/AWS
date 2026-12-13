"use client";

import { isSignInWithEmailLink, signInWithEmailLink } from "firebase/auth";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { fetchMe } from "@/lib/api/client";
import { isAllowedKiitEmail } from "@/lib/env";
import { getFirebaseClientAuth } from "@/lib/firebase/client";

const PENDING_EMAIL_KEY = "routiq_pending_email";

export function VerifyEmailHandler() {
  const router = useRouter();
  const [needsEmail, setNeedsEmail] = useState(false);
  const [emailInput, setEmailInput] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [status, setStatus] = useState("Verifying your university sign-in link...");

  async function completeVerification(email: string) {
    if (!isAllowedKiitEmail(email)) {
      setError("Only official @kiit.ac.in student emails are allowed.");
      return;
    }
    const auth = getFirebaseClientAuth();
    if (!auth) {
      setError("Firebase client is not configured.");
      return;
    }
    try {
      const cred = await signInWithEmailLink(auth, email, window.location.href);
      window.localStorage.removeItem(PENDING_EMAIL_KEY);
      const token = await cred.user.getIdToken();
      const me = await fetchMe(token);
      if (!me.termsAcceptedAt) {
        router.replace("/onboarding");
      } else {
        router.replace("/dashboard");
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Email verification failed.");
    }
  }

  useEffect(() => {
    let cancelled = false;

    async function verifyFromUrl() {
      await Promise.resolve();
      if (cancelled) return;

      const auth = getFirebaseClientAuth();
      if (!auth) {
        setError("Firebase client is not configured.");
        return;
      }
      if (!isSignInWithEmailLink(auth, window.location.href)) {
        setError("This link is not a valid Firebase sign-in link.");
        return;
      }
      const storedEmail = window.localStorage.getItem(PENDING_EMAIL_KEY);
      if (!storedEmail) {
        setNeedsEmail(true);
        setStatus("Confirm your university email to finish signing in.");
        return;
      }
      await completeVerification(storedEmail);
    }

    void verifyFromUrl();
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <h2 className="text-base font-semibold text-slate-900">Email verification</h2>
      <p className="mt-1 text-sm text-slate-600">{status}</p>

      {needsEmail ? (
        <form
          className="mt-4 space-y-3"
          onSubmit={(e) => {
            e.preventDefault();
            if (emailInput.trim()) {
              void completeVerification(emailInput.trim());
            }
          }}
        >
          <label htmlFor="confirm-email" className="block text-sm font-medium text-slate-700">
            University email
          </label>
          <input
            id="confirm-email"
            type="email"
            value={emailInput}
            onChange={(e) => setEmailInput(e.target.value)}
            placeholder="student@kiit.ac.in"
            className="min-h-11 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-base"
          />
          <button
            type="submit"
            className="min-h-11 w-full rounded-xl bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white"
          >
            Complete sign-in
          </button>
        </form>
      ) : null}

      {error ? (
        <p role="alert" className="mt-3 rounded-lg bg-rose-50 p-3 text-xs text-rose-900">
          {error}
        </p>
      ) : null}
    </div>
  );
}
