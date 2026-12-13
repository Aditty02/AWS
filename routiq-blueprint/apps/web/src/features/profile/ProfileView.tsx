"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { useAuthToken } from "@/hooks/useAuthToken";
import {
  addSafetyContact,
  fetchMe,
  fetchMyNotifications,
  fetchMyPreferences,
  fetchMyVehicles,
  fetchSafetyContacts,
  markNotificationRead,
  registerVehicle,
  updateMyPreferences,
  updateMyProfile,
} from "@/lib/api/client";
import type { GroupPreference, NotificationItem, SafetyContact, StudentMe, Vehicle } from "@/types/api";

export function ProfileView() {
  const { ready, token } = useAuthToken();

  const [me, setMe] = useState<StudentMe | null>(null);
  const [displayName, setDisplayName] = useState("");
  const [groupPref, setGroupPref] = useState<GroupPreference>("MIXED");
  const [vehicles, setVehicles] = useState<Vehicle[]>([]);
  const [contacts, setContacts] = useState<SafetyContact[]>([]);
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);

  const [vehicleType, setVehicleType] = useState<"CAR" | "TWO_WHEELER">("CAR");
  const [makeModel, setMakeModel] = useState("");
  const [color, setColor] = useState("");
  const [regLast4, setRegLast4] = useState("");
  const [seatCapacity, setSeatCapacity] = useState(3);

  const [contactName, setContactName] = useState("");
  const [contactPhone, setContactPhone] = useState("");
  const [smsConsent, setSmsConsent] = useState(true);

  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) {
      return;
    }
    Promise.all([
      fetchMe(token),
      fetchMyPreferences(token),
      fetchMyVehicles(token),
      fetchSafetyContacts(token),
      fetchMyNotifications(token),
    ])
      .then(([meRes, prefRes, vehiclesRes, contactRes, notifRes]) => {
        setMe(meRes);
        setDisplayName(meRes.displayName);
        setGroupPref(prefRes.groupPreference);
        setVehicles(vehiclesRes);
        setContacts(contactRes);
        setNotifications(notifRes);
      })
      .catch((err: unknown) => {
        setError(err instanceof Error ? err.message : "Could not load student profile.");
      });
  }, [token]);

  if (!ready) {
    return <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">Loading profile...</div>;
  }

  if (!token) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
        <p>Sign in with your university email to view and manage your student profile, vehicles, and safety contacts.</p>
        <Link href="/sign-in" className="mt-3 inline-block font-semibold text-sky-700 hover:underline">
          Go to sign-in
        </Link>
      </div>
    );
  }

  async function saveProfile(event: React.FormEvent) {
    event.preventDefault();
    if (!token) return;
    setError(null);
    setStatusMessage(null);
    try {
      const updated = await updateMyProfile(token, { displayName: displayName.trim() });
      await updateMyPreferences(token, { groupPreference: groupPref });
      setMe(updated);
      setStatusMessage("Profile and private matching preferences saved.");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to save profile.");
    }
  }

  async function addVehicle(event: React.FormEvent) {
    event.preventDefault();
    if (!token) return;
    setError(null);
    setStatusMessage(null);
    try {
      const created = await registerVehicle(token, {
        vehicleType,
        makeModel: makeModel.trim() || undefined,
        color: color.trim(),
        registrationLast4: regLast4.trim() || undefined,
        seatCapacity: vehicleType === "TWO_WHEELER" ? 1 : seatCapacity,
      });
      setVehicles((prev) => [created, ...prev]);
      setMakeModel("");
      setColor("");
      setRegLast4("");
      setStatusMessage("Vehicle added (status: UNVERIFIED).");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not register vehicle.");
    }
  }

  async function handleAddContact(event: React.FormEvent) {
    event.preventDefault();
    if (!token) return;
    setError(null);
    setStatusMessage(null);
    try {
      const created = await addSafetyContact(token, {
        contactName: contactName.trim(),
        contactPhoneE164: contactPhone.trim(),
        smsConsentGranted: smsConsent,
      });
      setContacts((prev) => [created, ...prev]);
      setContactName("");
      setContactPhone("");
      setStatusMessage("Emergency contact saved.");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not add safety contact.");
    }
  }

  return (
    <div className="space-y-6">
      {me ? (
        <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between">
            <p className="text-xs font-medium text-slate-500">{me.universityEmail}</p>
            {me.role === "ADMIN" ? (
              <Link href="/admin" className="text-xs font-semibold text-sky-700 hover:underline">
                Admin console
              </Link>
            ) : null}
          </div>
          <form onSubmit={saveProfile} className="mt-3 space-y-3">
            <div>
              <label htmlFor="profile-name" className="block text-sm font-medium text-slate-700">
                Display name
              </label>
              <input
                id="profile-name"
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3.5 py-2 text-base"
              />
            </div>

            <div>
              <label htmlFor="profile-pref" className="block text-sm font-medium text-slate-700">
                Private group preference
              </label>
              <select
                id="profile-pref"
                value={groupPref}
                onChange={(e) => setGroupPref(e.target.value as GroupPreference)}
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-base"
              >
                <option value="MIXED">Mixed groups</option>
                <option value="WOMEN_ONLY">Women-only groups</option>
                <option value="MEN_ONLY">Men-only groups</option>
              </select>
            </div>

            <button
              type="submit"
              className="min-h-11 w-full rounded-xl bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white"
            >
              Save profile & preferences
            </button>
          </form>
        </section>
      ) : null}

      <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <h2 className="text-base font-semibold text-slate-900">Your vehicles (for Offer a ride)</h2>
        {vehicles.length === 0 ? (
          <p className="mt-2 text-sm text-slate-600">No vehicles registered yet.</p>
        ) : (
          <ul className="mt-3 space-y-2">
            {vehicles.map((v) => (
              <li key={v.id} className="rounded-xl border border-slate-200 bg-slate-50 p-3 text-sm">
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-slate-900">
                    {v.makeModel || v.vehicleType} · {v.color}
                  </span>
                  <span className="rounded-full bg-slate-200 px-2 py-0.5 text-xs font-medium text-slate-800">
                    {v.verificationStatus}
                  </span>
                </div>
                <p className="mt-1 text-xs text-slate-600">
                  {v.seatCapacity} seat{v.seatCapacity === 1 ? "" : "s"}
                  {v.registrationLast4 ? ` · Ending ${v.registrationLast4}` : ""}
                </p>
              </li>
            ))}
          </ul>
        )}

        <form onSubmit={addVehicle} className="mt-4 space-y-3 border-t border-slate-200 pt-4">
          <h3 className="text-sm font-semibold text-slate-800">Add vehicle</h3>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label htmlFor="v-type" className="block text-xs font-medium text-slate-700">
                Type
              </label>
              <select
                id="v-type"
                value={vehicleType}
                onChange={(e) => setVehicleType(e.target.value as "CAR" | "TWO_WHEELER")}
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                <option value="CAR">Car</option>
                <option value="TWO_WHEELER">Two-wheeler</option>
              </select>
            </div>
            <div>
              <label htmlFor="v-seats" className="block text-xs font-medium text-slate-700">
                Seats
              </label>
              <input
                id="v-seats"
                type="number"
                min={1}
                max={vehicleType === "TWO_WHEELER" ? 1 : 8}
                value={vehicleType === "TWO_WHEELER" ? 1 : seatCapacity}
                onChange={(e) => setSeatCapacity(Number(e.target.value))}
                disabled={vehicleType === "TWO_WHEELER"}
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label htmlFor="v-color" className="block text-xs font-medium text-slate-700">
                Color
              </label>
              <input
                id="v-color"
                required
                value={color}
                onChange={(e) => setColor(e.target.value)}
                placeholder="Silver"
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="v-reg" className="block text-xs font-medium text-slate-700">
                Plate last 4 (optional)
              </label>
              <input
                id="v-reg"
                value={regLast4}
                onChange={(e) => setRegLast4(e.target.value)}
                placeholder="0101"
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
          </div>

          <div>
            <label htmlFor="v-model" className="block text-xs font-medium text-slate-700">
              Make / model (optional)
            </label>
            <input
              id="v-model"
              value={makeModel}
              onChange={(e) => setMakeModel(e.target.value)}
              placeholder="Swift / i20"
              className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm"
            />
          </div>

          <button
            type="submit"
            className="min-h-11 w-full rounded-xl border border-slate-900 px-4 py-2.5 text-sm font-semibold text-slate-900"
          >
            Register vehicle
          </button>
        </form>
      </section>

      <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <h2 className="text-base font-semibold text-slate-900">Safety & emergency contacts</h2>
        <p className="mt-1 text-xs text-slate-600">
          Private to you and authorized safe-arrival workflows only.
        </p>
        {contacts.length > 0 ? (
          <ul className="mt-3 space-y-2">
            {contacts.map((c) => (
              <li key={c.id} className="rounded-xl bg-slate-50 p-3 text-xs">
                <p className="font-semibold text-slate-900">{c.contactName}</p>
                <p className="text-slate-600">{c.contactPhoneE164}</p>
              </li>
            ))}
          </ul>
        ) : null}

        <form onSubmit={handleAddContact} className="mt-3 space-y-3 border-t border-slate-200 pt-3">
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
            <input
              required
              value={contactName}
              onChange={(e) => setContactName(e.target.value)}
              placeholder="Contact name"
              className="min-h-11 rounded-xl border border-slate-300 px-3 text-sm"
            />
            <input
              required
              value={contactPhone}
              onChange={(e) => setContactPhone(e.target.value)}
              placeholder="+919876543210"
              className="min-h-11 rounded-xl border border-slate-300 px-3 text-sm"
            />
          </div>
          <label className="flex items-center gap-2 text-xs text-slate-700">
            <input type="checkbox" checked={smsConsent} onChange={(e) => setSmsConsent(e.target.checked)} />
            Consent to safe-arrival contact alerts when enabled
          </label>
          <button
            type="submit"
            className="min-h-11 w-full rounded-xl border border-slate-900 px-4 py-2 text-sm font-semibold text-slate-900"
          >
            Save safety contact
          </button>
        </form>
      </section>

      <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <h2 className="text-base font-semibold text-slate-900">Notification inbox ({notifications.length})</h2>
        {notifications.length === 0 ? (
          <p className="mt-2 text-sm text-slate-600">No notifications yet.</p>
        ) : (
          <ul className="mt-3 space-y-2">
            {notifications.map((n) => (
              <li key={n.id} className="flex items-center justify-between gap-2 rounded-xl bg-slate-50 p-3 text-xs">
                <div>
                  <p className="font-semibold text-slate-900">{n.notificationType}</p>
                  <p className="text-slate-600">{n.payloadJson}</p>
                </div>
                {!n.readAt ? (
                  <button
                    type="button"
                    onClick={() =>
                      void markNotificationRead(token, n.id).then(() =>
                        setNotifications((prev) =>
                          prev.map((item) => (item.id === n.id ? { ...item, readAt: new Date().toISOString() } : item))
                        )
                      )
                    }
                    className="rounded-lg border border-slate-300 px-2.5 py-1 font-medium text-slate-700"
                  >
                    Mark read
                  </button>
                ) : (
                  <span className="text-slate-400">Read</span>
                )}
              </li>
            ))}
          </ul>
        )}
      </section>

      {statusMessage ? (
        <p role="status" className="rounded-xl bg-emerald-50 p-3 text-xs text-emerald-900">
          {statusMessage}
        </p>
      ) : null}
      {error ? (
        <p role="alert" className="rounded-xl bg-rose-50 p-3 text-xs text-rose-900">
          {error}
        </p>
      ) : null}
    </div>
  );
}
