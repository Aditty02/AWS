import { OnboardingForm } from "@/features/auth";

export default function OnboardingPage() {
  return (
    <div className="mx-auto max-w-md space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Welcome to Routiq</h1>
        <p className="mt-1 text-sm text-slate-600">
          Complete your student profile and consent once. Vehicle setup happens only if you offer a ride.
        </p>
      </div>
      <OnboardingForm />
    </div>
  );
}
