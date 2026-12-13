"use client";

import { useEffect, useId, useRef, useState } from "react";
import { getMapboxPublicToken } from "@/lib/mapbox/config";

export interface SelectedLocation {
  label: string;
  latitude: number;
  longitude: number;
}

interface MapboxFeature {
  id: string;
  place_name: string;
  text: string;
  center: [number, number]; // [lng, lat]
}

const KIIT_PRESETS: SelectedLocation[] = [
  { label: "KIIT North Gate", latitude: 20.3555, longitude: 85.8189 },
  { label: "KIIT Campus 15", latitude: 20.3532, longitude: 85.8198 },
  { label: "Patia Square", latitude: 20.3537, longitude: 85.8257 },
  { label: "Bhubaneswar Station", latitude: 20.2682, longitude: 85.8435 },
  { label: "Biju Patnaik Airport", latitude: 20.2444, longitude: 85.8178 },
];

interface Props {
  label: string;
  valueLabel: string;
  latitude: string;
  longitude: string;
  placeholder?: string;
  onSelect: (loc: SelectedLocation) => void;
  onRawChange?: (field: "label" | "latitude" | "longitude", value: string) => void;
  onUseCurrentGps?: () => void;
}

/**
 * Mobile-first Mapbox Geocoding autocomplete with KIIT campus quick-presets
 * and an optional collapsible raw-coordinate inspector.
 */
export function MapboxLocationAutocomplete({
  label,
  valueLabel,
  latitude,
  longitude,
  placeholder = "Search campus gate, Patia, station...",
  onSelect,
  onRawChange,
  onUseCurrentGps,
}: Props) {
  const inputId = useId();
  const token = getMapboxPublicToken();

  const [results, setResults] = useState<MapboxFeature[]>([]);
  const [open, setOpen] = useState(false);
  const [searching, setSearching] = useState(false);
  const containerRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    function handleOutsideClick(event: MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    }
    document.addEventListener("mousedown", handleOutsideClick);
    return () => document.removeEventListener("mousedown", handleOutsideClick);
  }, []);

  useEffect(() => {
    const trimmed = valueLabel.trim();
    if (!open || !token || trimmed.length < 2) {
      return;
    }

    const controller = new AbortController();
    const timer = window.setTimeout(async () => {
      setSearching(true);
      try {
        const url =
          `https://api.mapbox.com/geocoding/v5/mapbox.places/${encodeURIComponent(trimmed)}.json` +
          `?proximity=85.8189,20.3555&country=IN&limit=5&access_token=${encodeURIComponent(token)}`;
        const res = await fetch(url, { signal: controller.signal });
        if (!res.ok) return;
        const data = (await res.json()) as { features?: MapboxFeature[] };
        setResults(data.features ?? []);
      } catch {
        // Ignore aborted or offline autocomplete attempts; presets remain available.
      } finally {
        setSearching(false);
      }
    }, 280);

    return () => {
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [valueLabel, open, token]);

  return (
    <div ref={containerRef} className="relative space-y-2">
      <div className="flex items-center justify-between gap-2">
        <label htmlFor={inputId} className="block text-xs font-semibold text-slate-700">
          {label}
        </label>
        {onUseCurrentGps ? (
          <button
            type="button"
            onClick={onUseCurrentGps}
            className="min-h-8 rounded-full border border-sky-200 bg-sky-50 px-2.5 py-1 text-[11px] font-semibold text-sky-800 hover:bg-sky-100"
          >
            Use current GPS
          </button>
        ) : null}
      </div>

      <div className="relative">
        <input
          id={inputId}
          type="text"
          value={valueLabel}
          autoComplete="off"
          placeholder={placeholder}
          onFocus={() => setOpen(true)}
          onChange={(e) => {
            const val = e.target.value;
            setOpen(true);
            onRawChange?.("label", val);
          }}
          className="min-h-11 w-full rounded-xl border border-slate-200 bg-white px-3.5 py-2 pr-16 text-sm text-slate-900 shadow-inner focus:border-sky-500 focus:outline-none"
        />
        <span className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-[10px] font-medium text-slate-400">
          {searching ? "Searching..." : token ? "Mapbox" : "Presets"}
        </span>
      </div>

      {open && (results.length > 0 || valueLabel.trim().length < 2) ? (
        <ul
          role="listbox"
          aria-label={`${label} suggestions`}
          className="absolute z-20 max-h-60 w-full overflow-y-auto rounded-2xl border border-slate-200 bg-white p-1.5 shadow-xl"
        >
          {results.map((feat) => (
            <li key={feat.id}>
              <button
                type="button"
                onClick={() => {
                  const selected: SelectedLocation = {
                    label: feat.text || feat.place_name.split(",")[0] || feat.place_name,
                    latitude: Number(feat.center[1].toFixed(5)),
                    longitude: Number(feat.center[0].toFixed(5)),
                  };
                  setOpen(false);
                  onSelect(selected);
                }}
                className="flex w-full flex-col rounded-xl px-3 py-2 text-left text-xs hover:bg-sky-50"
              >
                <span className="font-semibold text-slate-900">{feat.text}</span>
                <span className="truncate text-[11px] text-slate-500">{feat.place_name}</span>
              </button>
            </li>
          ))}

          {results.length === 0 ? (
            <li className="px-2 py-1 text-[11px] font-medium text-slate-400">KIIT & Bhubaneswar quick picks</li>
          ) : null}
          {results.length === 0
            ? KIIT_PRESETS.map((preset) => (
                <li key={preset.label}>
                  <button
                    type="button"
                    onClick={() => {
                      setOpen(false);
                      onSelect(preset);
                    }}
                    className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-left text-xs hover:bg-emerald-50"
                  >
                    <span className="font-semibold text-slate-900">{preset.label}</span>
                    <span className="text-[11px] text-slate-500">
                      {preset.latitude.toFixed(3)}, {preset.longitude.toFixed(3)}
                    </span>
                  </button>
                </li>
              ))
            : null}
        </ul>
      ) : null}

      <div className="flex flex-wrap gap-1.5">
        {KIIT_PRESETS.slice(0, 4).map((preset) => (
          <button
            key={preset.label}
            type="button"
            onClick={() => {
              setOpen(false);
              onSelect(preset);
            }}
            className="rounded-full border border-slate-200 bg-slate-50 px-2.5 py-1 text-[11px] font-medium text-slate-700 hover:border-sky-300 hover:bg-sky-50"
          >
            {preset.label}
          </button>
        ))}
      </div>

      <details className="text-[11px] text-slate-500">
        <summary className="cursor-pointer select-none hover:text-slate-700">
          Coordinates ({Number(latitude).toFixed(4)}, {Number(longitude).toFixed(4)})
        </summary>
        <div className="mt-1.5 grid grid-cols-2 gap-2">
          <input
            aria-label={`${label} latitude`}
            value={latitude}
            onChange={(e) => onRawChange?.("latitude", e.target.value)}
            className="min-h-9 rounded-lg border border-slate-200 bg-white px-2 text-xs text-slate-800"
          />
          <input
            aria-label={`${label} longitude`}
            value={longitude}
            onChange={(e) => onRawChange?.("longitude", e.target.value)}
            className="min-h-9 rounded-lg border border-slate-200 bg-white px-2 text-xs text-slate-800"
          />
        </div>
      </details>
    </div>
  );
}
