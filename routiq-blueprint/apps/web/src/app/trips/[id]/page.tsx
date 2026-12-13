import { ActiveTripView } from "@/features/trips";

export default async function ActiveTripPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <div className="mx-auto max-w-xl space-y-5">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Active Trip</h1>
        <p className="mt-1 text-sm text-slate-600">
          Foreground route tracking, pickup/drop-off updates, and safe-arrival check-in.
        </p>
      </div>
      <ActiveTripView groupId={id} />
    </div>
  );
}
