import { FindRideView } from "@/features/rides";

export default function FindRidePage() {
  return (
    <div className="mx-auto max-w-xl space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Find a ride</h1>
        <p className="mt-1 text-sm text-slate-600">
          Search nearby student offers with PostGIS proximity filtering and road-network estimates.
        </p>
      </div>
      <FindRideView />
    </div>
  );
}
