"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { useAuthToken } from "@/hooks/useAuthToken";
import {
  addSafetyContact,
  confirmMediaUpload,
  confirmSafetyContactVerification,
  fetchMe,
  fetchMyNotifications,
  fetchMyPreferences,
  fetchMyVehicles,
  fetchSafetyContacts,
  markNotificationRead,
  presignMediaUpload,
  registerVehicle,
  requestSafetyContactVerification,
  updateMyPreferences,
  updateMyProfile,
} from "@/lib/api/client";
import type {
  GroupPreference,
  NotificationItem,
  SafetyContact,
  StudentMe,
  Vehicle,
  VehicleType,
} from "@/types/api";

export function ProfileView() {
  const { ready, token } = useAuthToken();

  const [me, setMe] = useState<StudentMe | null>(null);
  const [displayName, setDisplayName] = useState("");
  const [groupPref, setGroupPref] = useState<GroupPreference>("MIXED");
  const [preferredWheeler, setPreferredWheeler] = useState<string>("");
  const [vehicles, setVehicles] = useState<Vehicle[]>([]);
  const [contacts, setContacts] = useState<SafetyContact[]>([]);
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);

  const [vehicleType, setVehicleType] = useState<VehicleType>("FOUR_WHEELER");
  const [customWheelers, setCustomWheelers] = useState(4);
  const [makeModel, setMakeModel] = useState("");
  const [color, setColor] = useState("");
  const [regLast4, setRegLast4] = useState("");
  const [seatCapacity, setSeatCapacity] = useState(3);

  const [contactName, setContactName] = useState("");
  const [contactPhone, setContactPhone] = useState("");
  const [smsConsent, setSmsConsent] = useState(true);
  const [otpCodes, setOtpCodes] = useState<Record<string, string>>({});
  const [uploadingAvatar, setUploadingAvatar] = useState(false);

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
        setPreferredWheeler(prefRes.preferredWheelerCount ? String(prefRes.preferredWheelerCount) : "");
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
        <p>Sign in with your @kiit.ac.in email to view and manage your student profile, vehicles, and safety contacts.</p>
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
      await updateMyPreferences(token, {
        groupPreference: groupPref,
        preferredWheelerCount: preferredWheeler ? Number(preferredWheeler) : null,
      });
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
    const maxSeats = vehicleType === "TWO_WHEELER" ? 1 : vehicleType === "THREE_WHEELER" ? 3 : seatCapacity;
    const wheelers =
      vehicleType === "TWO_WHEELER"
        ? 2
        : vehicleType === "THREE_WHEELER"
          ? 3
          : vehicleType === "FOUR_WHEELER" || vehicleType === "CAR"
            ? 4
            : customWheelers;

    try {
      const created = await registerVehicle(token, {
        vehicleType,
        wheelerCount: wheelers,
        makeModel: makeModel.trim() || undefined,
        color: color.trim(),
        registrationLast4: regLast4.trim() || undefined,
        seatCapacity: Math.min(seatCapacity, maxSeats),
      });
      setVehicles((prev) => [created, ...prev]);
      setMakeModel("");
      setColor("");
      setRegLast4("");
      setStatusMessage(`${created.wheelerCount}-wheeler added (status: UNVERIFIED).`);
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

  async function handleRequestOtp(contactId: string) {
    if (!token) return;
    setError(null);
    setStatusMessage(null);
    try {
      const res = await requestSafetyContactVerification(token, contactId);
      setStatusMessage(
        `Verification code dispatched (${res.dispatchStatus} via ${res.provider}). Ask your contact to share the 6-digit code.`
      );
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not send verification code.");
    }
  }

  async function handleConfirmOtp(contactId: string) {
    if (!token) return;
    const code = (otpCodes[contactId] ?? "").trim();
    if (!/^\d{6}$/.test(code)) {
      setError("Enter the 6-digit numeric verification code.");
      return;
    }
    setError(null);
    setStatusMessage(null);
    try {
      const verified = await confirmSafetyContactVerification(token, contactId, code);
      setContacts((prev) => prev.map((c) => (c.id === verified.id ? verified : c)));
      setOtpCodes((prev) => ({ ...prev, [contactId]: "" }));
      setStatusMessage(`${verified.contactName} verified for SMS trip passes and safe-arrival escalation.`);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Verification code did not match.");
    }
  }

  async function handleAvatarUpload(event: React.ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    if (!file || !token) return;
    setUploadingAvatar(true);
    setError(null);
    setStatusMessage(null);
    try {
      const intent = await presignMediaUpload(token, "PROFILE_AVATAR", file.type || "image/jpeg");
      if (intent.provider === "aws-s3") {
        const putRes = await fetch(intent.uploadUrl, {
          method: intent.uploadMethod,
          headers: intent.requiredHeaders,
          body: file,
        });
        if (!putRes.ok) {
          throw new Error(`S3 upload returned HTTP ${putRes.status}`);
        }
      }
      await confirmMediaUpload(token, intent.id);
      setMe((prev) => (prev ? { ...prev, avatarRef: intent.objectKey } : prev));
      setStatusMessage(`Profile avatar stored via ${intent.provider} (${intent.objectKey}).`);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not upload profile photo.");
    } finally {
      setUploadingAvatar(false);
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

            <div>
              <label htmlFor="profile-wheeler" className="block text-sm font-medium text-slate-700">
                Preferred ride vehicle (when riding)
              </label>
              <select
                id="profile-wheeler"
                value={preferredWheeler}
                onChange={(e) => setPreferredWheeler(e.target.value)}
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-base"
              >
                <option value="">Any wheeler (2, 3, or 4)</option>
                <option value="2">2-wheeler only</option>
                <option value="3">3-wheeler only</option>
                <option value="4">4-wheeler only</option>
              </select>
            </div>

            <button
              type="submit"
              className="min-h-11 w-full rounded-xl bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white"
            >
              Save profile & preferences
            </button>
          </form>

          <div className="mt-4 border-t border-slate-200 pt-3">
            <label htmlFor="avatar-file" className="block text-xs font-medium text-slate-700">
              Profile photo (signed S3 / local upload)
            </label>
            <input
              id="avatar-file"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              disabled={uploadingAvatar}
              onChange={(e) => void handleAvatarUpload(e)}
              className="mt-1.5 block w-full text-xs text-slate-600 file:mr-3 file:rounded-lg file:border-0 file:bg-slate-900 file:px-3 file:py-2 file:text-xs file:font-semibold file:text-white"
            />
            {me.avatarRef ? (
              <p className="mt-1 truncate text-[11px] text-slate-500">Stored key: {me.avatarRef}</p>
            ) : null}
          </div>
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
                    {v.makeModel || v.vehicleType} ({v.wheelerCount}-wheeler) · {v.color}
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
                Wheeler type
              </label>
              <select
                id="v-type"
                value={vehicleType}
                onChange={(e) => {
                  const next = e.target.value as VehicleType;
                  setVehicleType(next);
                  if (next === "TWO_WHEELER") setSeatCapacity(1);
                  else if (next === "THREE_WHEELER") setSeatCapacity(2);
                  else setSeatCapacity(3);
                }}
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                <option value="TWO_WHEELER">2-wheeler</option>
                <option value="THREE_WHEELER">3-wheeler</option>
                <option value="FOUR_WHEELER">4-wheeler</option>
                <option value="OTHER">Other (custom wheelers)</option>
              </select>
            </div>
            <div>
              <label htmlFor="v-seats" className="block text-xs font-medium text-slate-700">
                Passenger seats
              </label>
              <input
                id="v-seats"
                type="number"
                min={1}
                max={vehicleType === "TWO_WHEELER" ? 1 : vehicleType === "THREE_WHEELER" ? 3 : 8}
                value={vehicleType === "TWO_WHEELER" ? 1 : seatCapacity}
                onChange={(e) => setSeatCapacity(Number(e.target.value))}
                disabled={vehicleType === "TWO_WHEELER"}
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
          </div>

          {vehicleType === "OTHER" ? (
            <div>
              <label htmlFor="v-wheelers" className="block text-xs font-medium text-slate-700">
                Number of wheels (2–8)
              </label>
              <input
                id="v-wheelers"
                type="number"
                min={2}
                max={8}
                value={customWheelers}
                onChange={(e) => setCustomWheelers(Number(e.target.value))}
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
          ) : null}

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
              placeholder="Activa / Auto / Swift"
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
          <ul className="mt-3 space-y-2.5">
            {contacts.map((c) => (
              <li key={c.id} className="space-y-2 rounded-xl bg-slate-50 p-3 text-xs">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <p className="font-semibold text-slate-900">{c.contactName}</p>
                    <p className="text-slate-600">{c.contactPhoneE164}</p>
                  </div>
                  <div className="flex flex-wrap gap-1.5">
                    <span
                      className={`rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                        c.verifiedAt ? "bg-emerald-100 text-emerald-800" : "bg-amber-100 text-amber-900"
                      }`}
                    >
                      {c.verifiedAt ? "Verified" : "Unverified"}
                    </span>
                    <span className="rounded-full bg-white px-2 py-0.5 text-[11px] font-medium text-slate-700">
                      {c.smsConsentGranted ? "SMS consented" : "No SMS consent"}
                    </span>
                  </div>
                </div>
                {!c.verifiedAt ? (
                  <div className="flex flex-wrap items-center gap-2 pt-1">
                    <button
                      type="button"
                      onClick={() => void handleRequestOtp(c.id)}
                      className="min-h-10 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-semibold text-slate-800"
                    >
                      Send code
                    </button>
                    <input
                      value={otpCodes[c.id] ?? ""}
                      onChange={(e) => setOtpCodes((prev) => ({ ...prev, [c.id]: e.target.value }))}
                      placeholder="6-digit code"
                      maxLength={6}
                      inputMode="numeric"
                      className="min-h-10 w-32 rounded-lg border border-slate-300 bg-white px-2.5 text-xs"
                    />
                    <button
                      type="button"
                      onClick={() => void handleConfirmOtp(c.id)}
                      className="min-h-10 rounded-lg bg-slate-900 px-3 py-1.5 font-semibold text-white"
                    >
                      Verify
                    </button>
                  </div>
                ) : null}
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
