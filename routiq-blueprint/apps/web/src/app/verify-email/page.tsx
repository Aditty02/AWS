import { VerifyEmailHandler } from "@/features/auth";

export default function VerifyEmailPage() {
  return (
    <div className="mx-auto max-w-md space-y-6">
      <h1 className="text-2xl font-bold text-slate-900">Verify University Email</h1>
      <VerifyEmailHandler />
    </div>
  );
}
