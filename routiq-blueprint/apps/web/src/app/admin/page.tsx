import { AdminConsoleView } from "@/features/admin";

export default function AdminPage() {
  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Admin Moderation & Pickup Points</h1>
        <p className="mt-1 text-sm text-slate-600">
          Restricted operator console. All moderation and pickup verification actions are audited.
        </p>
      </div>
      <AdminConsoleView />
    </div>
  );
}
