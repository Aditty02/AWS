import { DashboardView } from "@/features/rides";

export default function DashboardPage() {
  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Student Dashboard</h1>
        <p className="mt-1 text-sm text-slate-600">
          Find a seat or offer seats on your next campus trip.
        </p>
      </div>
      <DashboardView />
    </div>
  );
}
