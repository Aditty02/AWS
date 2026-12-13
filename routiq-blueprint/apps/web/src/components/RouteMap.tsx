"use client";

import "mapbox-gl/dist/mapbox-gl.css";
import { useEffect, useRef } from "react";
import { getMapboxPublicToken } from "@/lib/mapbox/config";

export interface MapMarkerPoint {
  label: string;
  latitude: number;
  longitude: number;
  color?: string;
}

export interface RouteMapProps {
  origin: MapMarkerPoint;
  destination: MapMarkerPoint;
  routeCoordinatesLngLat?: [number, number][] | null;
  liveMarkers?: MapMarkerPoint[];
  distanceMeters?: number;
  durationSeconds?: number;
}

/**
 * Renders an interactive Mapbox GL JS map when NEXT_PUBLIC_MAPBOX_PUBLIC_TOKEN is set,
 * and falls back to an accessible route summary card when offline/unconfigured.
 */
export function RouteMap({
  origin,
  destination,
  routeCoordinatesLngLat,
  liveMarkers = [],
  distanceMeters,
  durationSeconds,
}: RouteMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const token = getMapboxPublicToken();

  useEffect(() => {
    if (!token || !containerRef.current) {
      return;
    }

    let cancelled = false;
    let mapInstance: { remove: () => void } | null = null;

    async function initMap() {
      const mapboxgl = (await import("mapbox-gl")).default;
      if (cancelled || !containerRef.current) {
        return;
      }

      mapboxgl.accessToken = token;
      const map = new mapboxgl.Map({
        container: containerRef.current,
        style: "mapbox://styles/mapbox/streets-v12",
        center: [origin.longitude, origin.latitude],
        zoom: 12.5,
      });
      mapInstance = map;

      new mapboxgl.Marker({ color: "#0f172a" })
        .setLngLat([origin.longitude, origin.latitude])
        .setPopup(new mapboxgl.Popup().setText(origin.label))
        .addTo(map);

      new mapboxgl.Marker({ color: "#0284c7" })
        .setLngLat([destination.longitude, destination.latitude])
        .setPopup(new mapboxgl.Popup().setText(destination.label))
        .addTo(map);

      for (const m of liveMarkers) {
        new mapboxgl.Marker({ color: m.color || "#059669" })
          .setLngLat([m.longitude, m.latitude])
          .setPopup(new mapboxgl.Popup().setText(m.label))
          .addTo(map);
      }

      map.on("load", () => {
        if (routeCoordinatesLngLat && routeCoordinatesLngLat.length >= 2) {
          map.addSource("routiq-route", {
            type: "geojson",
            data: {
              type: "Feature",
              properties: {},
              geometry: {
                type: "LineString",
                coordinates: routeCoordinatesLngLat,
              },
            },
          });
          map.addLayer({
            id: "routiq-route-line",
            type: "line",
            source: "routiq-route",
            layout: { "line-join": "round", "line-cap": "round" },
            paint: { "line-color": "#0284c7", "line-width": 4 },
          });
        }
      });
    }

    void initMap();
    return () => {
      cancelled = true;
      mapInstance?.remove();
    };
  }, [token, origin, destination, routeCoordinatesLngLat, liveMarkers]);

  return (
    <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
      {token ? (
        <div ref={containerRef} className="h-56 w-full sm:h-72" aria-label="Trip route map" />
      ) : (
        <div className="bg-slate-50 p-4 text-xs text-slate-700">
          <p className="font-semibold text-slate-900">Mapbox GL JS preview pending public token</p>
          <p className="mt-1">
            Origin: {origin.label} ({origin.latitude.toFixed(4)}, {origin.longitude.toFixed(4)}) → Destination:{" "}
            {destination.label} ({destination.latitude.toFixed(4)}, {destination.longitude.toFixed(4)})
          </p>
        </div>
      )}
      {distanceMeters && durationSeconds ? (
        <div className="border-t border-slate-200 bg-white px-4 py-2.5 text-xs font-medium text-slate-700">
          Road route: {(distanceMeters / 1000).toFixed(1)} km · ~{Math.max(1, Math.round(durationSeconds / 60))} min
        </div>
      ) : null}
    </div>
  );
}
