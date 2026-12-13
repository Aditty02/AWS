"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { useAuthToken } from "@/hooks/useAuthToken";
import { acceptProposal, declineProposal, fetchMe, fetchProposal } from "@/lib/api/client";
import type { MatchProposal, StudentMe } from "@/types/api";

export function MatchReviewView({ proposalId }: { proposalId: string }) {
  const router = useRouter();
  const { ready, token } = useAuthToken();

  const [me, setMe] = useState<StudentMe | null>(null);
  const [proposal, setProposal] = useState<MatchProposal | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadData = useCallback(async () => {
    if (!token) return;
    try {
      const [meRes, propRes] = await Promise.all([fetchMe(token), fetchProposal(token, proposalId)]);
      setMe(meRes);
      setProposal(propRes);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not load match proposal.");
    }
  }, [token, proposalId]);

  useEffect(() => {
    let active = true;
    void Promise.resolve().then(() => {
      if (active) return loadData();
    });
    return () => {
      active = false;
    };
  }, [loadData]);

  if (!ready) {
    return <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">Loading match...</div>;
  }

  if (!token) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
        <p>Sign in with your university email to review and respond to match proposals.</p>
        <Link href="/sign-in" className="mt-3 inline-block font-semibold text-sky-700 hover:underline">
          Go to sign-in
        </Link>
      </div>
    );
  }

  let explanationText = "";
  if (proposal?.explanationJson) {
    try {
      const parsed = JSON.parse(proposal.explanationJson) as { reason?: string };
      explanationText = parsed.reason || "";
    } catch {
      explanationText = "";
    }
  }

  const isDriver = Boolean(me && proposal && me.id === proposal.driverStudentId);
  const alreadyAcceptedByMe = Boolean(
    proposal && (isDriver ? proposal.driverAcceptedAt !== null : proposal.riderAcceptedAt !== null)
  );
  const canAct = Boolean(
    proposal &&
      ["PROPOSED", "ACCEPTED_BY_DRIVER", "ACCEPTED_BY_RIDERS"].includes(proposal.status) &&
      !alreadyAcceptedByMe
  );

  async function handleAccept() {
    if (!token || !proposal) return;
    setSubmitting(true);
    setError(null);
    try {
      const updated = await acceptProposal(token, proposal.id, crypto.randomUUID());
      setProposal(updated);
      if (updated.confirmedGroupId) {
        router.push(`/groups/${updated.confirmedGroupId}`);
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not accept match proposal.");
    } finally {
      setSubmitting(false);
    }
  }

  async function handleDecline() {
    if (!token || !proposal) return;
    setSubmitting(true);
    setError(null);
    try {
      const updated = await declineProposal(token, proposal.id);
      setProposal(updated);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not decline match proposal.");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="space-y-4">
      {error ? (
        <p role="alert" className="rounded-xl bg-rose-50 p-3 text-xs text-rose-900">
          {error}
        </p>
      ) : null}

      {proposal ? (
        <div className="space-y-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wide text-sky-700">
              Match score {Math.round(proposal.score)}/100
            </span>
            <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-800">
              {proposal.status}
            </span>
          </div>

          <div>
            <p className="text-lg font-bold text-slate-900">
              {proposal.originLabel} → {proposal.destinationLabel}
            </p>
            <p className="mt-1 text-sm text-slate-600">
              Host: {proposal.driverDisplayName} · Rider: {proposal.riderDisplayName}
            </p>
          </div>

          {explanationText ? (
            <p className="rounded-xl bg-sky-50 p-3.5 text-sm text-sky-950">{explanationText}</p>
          ) : null}

          <div className="grid grid-cols-2 gap-3 text-xs text-slate-600">
            <div className="rounded-xl bg-slate-50 p-3">
              <p className="font-semibold text-slate-900">Walk estimate</p>
              <p className="mt-0.5">{proposal.walkMeters} m</p>
            </div>
            <div className="rounded-xl bg-slate-50 p-3">
              <p className="font-semibold text-slate-900">Added detour</p>
              <p className="mt-0.5">{Math.round(proposal.detourSeconds / 60)} min</p>
            </div>
          </div>

          {proposal.estimatedCostCapInr ? (
            <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs text-emerald-950">
              <p className="font-semibold">Fare lock cap: max ₹{proposal.estimatedCostCapInr} per student</p>
              <p className="mt-0.5 text-emerald-900">
                Transparent cost-sharing estimate cap before confirmation; not a commercial taxi fare. Locked cap requires re-acceptance if increased.
              </p>
            </div>
          ) : null}

          {proposal.confirmedGroupId ? (
            <Link
              href={`/groups/${proposal.confirmedGroupId}`}
              className="flex min-h-12 w-full items-center justify-center rounded-xl bg-emerald-700 px-4 py-3 text-sm font-semibold text-white"
            >
              Open confirmed group
            </Link>
          ) : canAct ? (
            <div className="grid grid-cols-2 gap-3 pt-2">
              <button
                type="button"
                disabled={submitting}
                onClick={handleDecline}
                className="min-h-12 rounded-xl border border-slate-300 px-4 py-3 text-sm font-semibold text-slate-800"
              >
                Decline
              </button>
              <button
                type="button"
                disabled={submitting}
                onClick={handleAccept}
                className="min-h-12 rounded-xl bg-slate-900 px-4 py-3 text-sm font-semibold text-white"
              >
                {submitting ? "Confirming..." : "Accept match"}
              </button>
            </div>
          ) : (
            <p className="text-xs text-slate-600">
              {alreadyAcceptedByMe ? "Waiting for the other participant to accept." : "This proposal is no longer pending."}
            </p>
          )}
        </div>
      ) : null}
    </div>
  );
}
