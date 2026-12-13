import { OfferRideView } from "@/features/rides";

export default function OfferRidePage() {
  return (
    <div className="mx-auto max-w-xl space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Offer a ride</h1>
        <p className="mt-1 text-sm text-slate-600">
          Share empty seats from your registered vehicle with verified students.
        </p>
      </div>
      <OfferRideView />
    </div>
  );
}
