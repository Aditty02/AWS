import { MatchReviewView } from "@/features/matches";

export default async function MatchDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <div className="mx-auto max-w-xl space-y-5">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Match Proposal</h1>
        <p className="mt-1 text-sm text-slate-600">
          Explicit acceptance is required from both host and passenger before seats are reserved.
        </p>
      </div>
      <MatchReviewView proposalId={id} />
    </div>
  );
}
