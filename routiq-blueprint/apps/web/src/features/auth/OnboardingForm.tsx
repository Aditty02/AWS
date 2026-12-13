"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useAuthToken } from "@/hooks/useAuthToken";
import { updateMyPreferences, updateMyProfile } from "@/lib/api/client";
import type { GroupPreference } from "@/types/api";

export function OnboardingForm() {
  const router = useRouter();
  const { ready, token } = useAuthToken();

  const [displayName, setDisplayName] = useState("");
  const [groupPreference, setGroupPreference] = useState<GroupPreference>("MIXED");
  const [acceptedTerms, setAcceptedTerms] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleSubmit(event: React.FormEvent) {
    event.preventDefault();
    setError(null);
    if (!token) {
      setError("Sign in with your university email first.");
      return;
    }
    if (displayName.trim().length < 2) {
      setError("Enter a display name (at least 2 characters).");
      return;
    }
    if (!acceptedTerms) {
      setError("Accept the privacy, location-sharing, and safety notice to continue.");
      return;
    }

    setSubmitting(true);
    try {
      await updateMyProfile(token, { displayName: displayName.trim(), acceptTerms: true });
      await updateMyPreferences(token, { groupPreference });
      router.replace("/dashboard");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not save onboarding profile.");
    } finally {
      setSubmitting(false);
    }
  }

  if (!ready) {
    return <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">Loading session...</div>;
  }

  if (!token) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
        <p>Sign in with your verified university email before completing onboarding.</p>
        <Link href="/sign-in" className="mt-3 inline-block font-semibold text-sky-700 hover:underline">
          Go to sign-in
        </Link>
      </div>
    );
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <p className="text-xs font-semibold uppercase tracking-wide text-sky-700">Step 2 of 3 · Profile & Consent</p>

      <div>
        <label htmlFor="display-name" className="block text-sm font-medium text-slate-700">
          Display name
        </label>
        <input
          id="display-name"
          type="text"
          value={displayName}
          onChange={(e) => setDisplayName(e.target.value)}
          placeholder="Your name shown to matched trip members"
          className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-base"
        />
      </div>

      <div>
        <label htmlFor="group-pref" className="block text-sm font-medium text-slate-700">
          Private matching preference
        </label>
        <select
          id="group-pref"
          value={groupPreference}
          onChange={(e) => setGroupPreference(e.target.value as GroupPreference)}
          className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-base"
        >
          <option value="MIXED">Mixed groups (default)</option>
          <option value="WOMEN_ONLY">Women-only groups</option>
          <option value="MEN_ONLY">Men-only groups</option>
        </select>
        <p className="mt-1 text-xs text-slate-500">
          Kept private on the server; used only for matching compatibility and never shown publicly.
        </p>
      </div>

      <label className="flex items-start gap-3 rounded-xl border border-slate-200 bg-slate-50 p-3.5 text-xs text-slate-700">
        <input
          type="checkbox"
          checked={acceptedTerms}
          onChange={(e) => setAcceptedTerms(e.target.checked)}
          className="mt-0.5 h-5 w-5 rounded border-slate-300"
        />
        <span>
          I understand live location is shared only during confirmed active trips while this PWA is in the foreground, does not guarantee background GPS tracking, and does not replace emergency services.
        </span>
      </label>

      {error ? (
        <p role="alert" className="rounded-lg bg-rose-50 p-3 text-xs text-rose-900">
          {error}
        </p>
      ) : null}

      <button
        type="submit"
        disabled={submitting}
        className="min-h-12 w-full rounded-xl bg-slate-900 px-4 py-3 text-sm font-semibold text-white hover:bg-slate-800 disabled:bg-slate-300"
      >
        {submitting ? "Saving..." : "Continue to dashboard"}
      </button>
    </form>
  );
}
