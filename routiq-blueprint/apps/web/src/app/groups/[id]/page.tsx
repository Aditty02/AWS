import { GroupDetailView } from "@/features/groups";

export default async function GroupDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <div className="mx-auto max-w-xl space-y-5">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Confirmed Ride Group</h1>
        <p className="mt-1 text-sm text-slate-600">
          Live location stays disabled until the trip starts and sharing is explicitly enabled.
        </p>
      </div>
      <GroupDetailView groupId={id} />
    </div>
  );
}
