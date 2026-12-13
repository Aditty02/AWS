import { ProfileView } from "@/features/profile";

export default function ProfilePage() {
  return (
    <div className="mx-auto max-w-xl space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Student Profile</h1>
        <p className="mt-1 text-sm text-slate-600">
          Manage your display name, private matching preferences, and vehicles.
        </p>
      </div>
      <ProfileView />
    </div>
  );
}
