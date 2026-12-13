"use client";

import { sendSignInLinkToEmail } from "firebase/auth";
import { useState } from "react";
import { getPublicEnv, isAllowedKiitEmail, isFirebaseClientConfigured } from "@/lib/env";
import { getFirebaseClientAuth } from "@/lib/firebase/client";

const PENDING_EMAIL_KEY = "routiq_pending_email";

export function AuthStatusCard() {
  const [email, setEmail] = useState("");
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const configured = isFirebaseClientConfigured(getPublicEnv());

  async function handleSubmit(event: React.FormEvent) {
    event.preventDefault();
    setErrorMessage(null);
    setStatusMessage(null);

    const trimmed = email.trim();
    if (!isAllowedKiitEmail(trimmed)) {
      setErrorMessage("Only official @kiit.ac.in student emails (e.g. 25051606@kiit.ac.in) are allowed.");
      return;
    }

    const auth = getFirebaseClientAuth();
    if (!auth) {
      setErrorMessage("Firebase client keys are not configured in .env.local.");
      return;
    }

    setSubmitting(true);
    try {
      const continueUrl = `${window.location.origin}/verify-email`;
      await sendSignInLinkToEmail(auth, trimmed, {
        url: continueUrl,
        handleCodeInApp: true,
      });
      window.localStorage.setItem(PENDING_EMAIL_KEY, trimmed);
      setStatusMessage(`Sign-in link sent to ${trimmed}. Open the link on this device to continue.`);
    } catch (err: unknown) {
      setErrorMessage(err instanceof Error ? err.message : "Could not send sign-in link.");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-center justify-between gap-2">
        <h2 className="text-base font-semibold text-slate-900">Step 1 of 3 · University email</h2>
        <span
          className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${
            configured ? "bg-emerald-100 text-emerald-800" : "bg-slate-100 text-slate-700"
          }`}
        >
          {configured ? "Firebase ready" : "Firebase env pending"}
        </span>
      </div>

      <form className="mt-4 space-y-3" onSubmit={handleSubmit}>
        <label htmlFor="university-email" className="block text-sm font-medium text-slate-700">
          University email
        </label>
        <input
          id="university-email"
          type="email"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          placeholder="25051606@kiit.ac.in"
          autoComplete="email"
          className="min-h-11 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-base text-slate-900 focus:border-slate-900 focus:outline-none"
        />
        <button
          type="submit"
          disabled={!configured || submitting}
          className="min-h-11 w-full rounded-xl bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white hover:bg-slate-800 disabled:cursor-not-allowed disabled:bg-slate-300"
        >
          {submitting
            ? "Sending link..."
            : configured
              ? "Send email sign-in link"
              : "Configure NEXT_PUBLIC_FIREBASE_* to enable"}
        </button>
      </form>

      {statusMessage ? (
        <p role="status" className="mt-3 rounded-lg bg-emerald-50 p-3 text-xs text-emerald-900">
          {statusMessage}
        </p>
      ) : null}
      {errorMessage ? (
        <p role="alert" className="mt-3 rounded-lg bg-rose-50 p-3 text-xs text-rose-900">
          {errorMessage}
        </p>
      ) : null}
    </div>
  );
}
