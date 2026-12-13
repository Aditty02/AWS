import { TimetableView } from "@/features/timetable";

export default function TimetablePage() {
  return (
    <div className="mx-auto max-w-xl space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Timetable & Missed-Class Rescue</h1>
        <p className="mt-1 text-sm text-slate-600">
          Set your weekly classes for evening autopilot or update your ride window when a class shifts.
        </p>
      </div>
      <TimetableView />
    </div>
  );
}
