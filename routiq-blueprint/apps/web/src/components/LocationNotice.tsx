export function LocationNotice() {
  return (
    <aside
      aria-label="Location sharing limitations"
      className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950"
    >
      <p className="font-semibold">Web PWA location sharing notice</p>
      <p className="mt-1 text-amber-900">
        Location permission is requested only when an active trip begins. Web browsers may pause GPS updates when the screen locks or the tab is backgrounded, so active-trip sharing and route checks are best-effort while this app is in the foreground and do not replace emergency services.
      </p>
    </aside>
  );
}
