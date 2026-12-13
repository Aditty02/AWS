import Link from "next/link";
import { AuthStatusCard } from "@/features/auth";

export default function SignInPage() {
  return (
    <div className="mx-auto max-w-md space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Student Sign-In</h1>
        <p className="mt-1 text-sm text-slate-600">
          Verify your university email via Firebase passwordless email-link sign-in. Backend domain checks enforce KIIT eligibility.
        </p>
      </div>
      <AuthStatusCard />
      <p className="text-sm text-slate-600">
        <Link href="/" className="font-medium text-sky-700 hover:underline">
          Back to overview
        </Link>
      </p>
    </div>
  );
}
