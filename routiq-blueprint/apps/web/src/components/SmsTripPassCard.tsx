"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { fetchSafetyContacts, fetchSmsTripPasses, sendSmsTripPass } from "@/lib/api/client";
import type { SafetyContact, SmsTripPass } from "@/types/api";

interface Props {
  token: string;
  groupId: string;
  groupStatus: string;
}

/**
 * Shared mobile-first card allowing active riders/drivers to text a no-smartphone trip pass
 * to a verified, SMS-consented family or emergency contact.
 */
export function SmsTripPassCard({ token, groupId, groupStatus }: Props) {
  const [contacts, setContacts] = useState<SafetyContact[]>([]);
  const [passes, setPasses] = useState<SmsTripPass[]>([]);
  const [selectedContactId, setSelectedContactId] = useState("");
  const [sending, setSending] = useState(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    Promise.all([fetchSafetyContacts(token), fetchSmsTripPasses(token, groupId)])
      .then(([loadedContacts, loadedPasses]) => {
        if (!active) return;
        setContacts(loadedContacts);
        setPasses(loadedPasses);
        const preferred = loadedContacts.find((c) => Boolean(c.verifiedAt) && c.smsConsentGranted);
        if (preferred) {
          setSelectedContactId(preferred.id);
        }
      })
      .catch(() => {
        // Group screen handles top-level load errors; keep optional card non-blocking.
      });
    return () => {
      active = false;
    };
  }, [token, groupId]);

  const eligibleContacts = contacts.filter((c) => Boolean(c.verifiedAt) && c.smsConsentGranted);
  const canSendNow = groupStatus === "CONFIRMED" || groupStatus === "IN_PROGRESS";

  async function handleSendPass(event: React.FormEvent) {
    event.preventDefault();
    if (!selectedContactId || !canSendNow) return;
    setSending(true);
    setError(null);
    setStatusMessage(null);
    try {
      const created = await sendSmsTripPass(token, groupId, selectedContactId, crypto.randomUUID());
      setPasses((prev) => [created, ...prev]);
      setStatusMessage(`Trip pass ${created.passCode} queued/sent (${created.status}) via ${created.provider}.`);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not send SMS trip pass.");
    } finally {
      setSending(false);
    }
  }

  return (
    <section className="space-y-3 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-center justify-between gap-2">
        <h3 className="text-base font-semibold text-slate-900">No-smartphone SMS trip pass</h3>
        <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-[11px] font-medium text-slate-700">
          Family SMS
        </span>
      </div>
      <p className="text-xs text-slate-600">
        Send driver, vehicle, pickup gate, and fare-cap details by SMS so family contacts do not need the Routiq app.
        SMS delivery relies on cellular networks and does not replace emergency services.
      </p>

      {canSendNow ? (
        eligibleContacts.length > 0 ? (
          <form onSubmit={handleSendPass} className="space-y-2.5">
            <label htmlFor={`sms-contact-${groupId}`} className="block text-xs font-medium text-slate-700">
              Verified & consented contact
            </label>
            <select
              id={`sms-contact-${groupId}`}
              value={selectedContactId}
              onChange={(e) => setSelectedContactId(e.target.value)}
              className="min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm"
            >
              {eligibleContacts.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.contactName} ({c.contactPhoneE164})
                </option>
              ))}
            </select>
            <button
              type="submit"
              disabled={sending || !selectedContactId}
              className="min-h-11 w-full rounded-xl bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white disabled:opacity-50"
            >
              {sending ? "Sending SMS trip pass..." : "Send SMS trip pass"}
            </button>
          </form>
        ) : (
          <div className="rounded-xl bg-amber-50 p-3 text-xs text-amber-950">
            <p>Add and verify an emergency contact with SMS consent enabled before sending a trip pass.</p>
            <Link href="/profile" className="mt-1.5 inline-block font-semibold text-sky-800 hover:underline">
              Verify safety contact in Profile →
            </Link>
          </div>
        )
      ) : null}

      {statusMessage ? (
        <p role="status" className="rounded-xl bg-emerald-50 p-2.5 text-xs text-emerald-900">
          {statusMessage}
        </p>
      ) : null}
      {error ? (
        <p role="alert" className="rounded-xl bg-rose-50 p-2.5 text-xs text-rose-900">
          {error}
        </p>
      ) : null}

      {passes.length > 0 ? (
        <ul className="space-y-2 border-t border-slate-100 pt-3">
          {passes.map((pass) => (
            <li key={pass.id} className="rounded-xl bg-slate-50 p-3 text-xs">
              <div className="flex items-center justify-between gap-2">
                <span className="font-semibold text-slate-900">
                  {pass.passCode} → {pass.recipientName}
                </span>
                <span className="rounded-full bg-white px-2 py-0.5 text-[11px] font-medium text-slate-700">
                  {pass.status} · {pass.provider}
                </span>
              </div>
              <p className="mt-1 text-slate-600">{pass.messageBody}</p>
            </li>
          ))}
        </ul>
      ) : null}
    </section>
  );
}
