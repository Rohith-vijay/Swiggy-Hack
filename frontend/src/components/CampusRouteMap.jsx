import React, { useEffect, useRef } from 'react';
import L from 'leaflet';

const BATCH_COLORS = ['#059669', '#2563EB', '#D97706', '#7C3AED', '#DB2777', '#0891B2'];

export default function CampusRouteMap({
  gates = [],
  restaurants = [],
  batches = [],
  selectedBatchId = null,
  height = '440px',
}) {
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const layerRef = useRef(null);
  const fittedKeyRef = useRef('');

  useEffect(() => {
    if (!containerRef.current || mapRef.current) return;

    const map = L.map(containerRef.current, {
      center: [16.455, 80.625],
      zoom: 13,
      zoomControl: true,
    });

    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors',
      maxZoom: 18,
    }).addTo(map);

    layerRef.current = L.layerGroup().addTo(map);
    mapRef.current = map;

    return () => {
      map.remove();
      mapRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const layer = layerRef.current;
    if (!map || !layer) return;

    layer.clearLayers();
    const bounds = [];

    const activeGateCounts = {};
    batches.forEach((b) => {
      if (b.status !== 'DELIVERED') {
        activeGateCounts[b.gateId] = (activeGateCounts[b.gateId] || 0) + (b.orderIdsCsv ? b.orderIdsCsv.split(',').length : 0);
      }
    });

    // 1. Campus Gates
    gates.forEach((g) => {
      bounds.push([g.latitude, g.longitude]);
      const count = activeGateCounts[g.id] || 0;
      const badge = count > 0 ? `<span style="background:#FC8019;color:#fff;padding:0 5px;border-radius:999px;margin-left:4px;font-size:10px;">${count}</span>` : '';
      const icon = L.divIcon({
        className: 'custom-gate-pin',
        html: `<div style="background:#0F172A;color:#fff;padding:4px 8px;border-radius:999px;font-size:11px;font-weight:700;border:2px solid #FC8019;white-space:nowrap;box-shadow:0 2px 8px rgba(0,0,0,0.3);">🎓 ${g.code || 'GATE'}${badge}</div>`,
        iconSize: [104, 26],
        iconAnchor: [52, 13],
      });
      L.marker([g.latitude, g.longitude], { icon })
        .bindPopup(
          `<strong>${g.name}</strong><br/><span style="font-size:12px;color:#475569;">${g.pickupInstructions || ''}</span><br/><span style="font-size:11px;color:#059669;font-weight:600;">Active orders inbound: ${count}</span>`
        )
        .addTo(layer);
    });

    // 2. Restaurants
    restaurants.forEach((r) => {
      bounds.push([r.latitude, r.longitude]);
      const shortTag = r.id.replace('REST-', '');
      const icon = L.divIcon({
        className: 'custom-rest-pin',
        html: `<div style="background:#FC8019;color:#fff;padding:3px 7px;border-radius:8px;font-size:11px;font-weight:700;border:2px solid #fff;white-space:nowrap;box-shadow:0 2px 6px rgba(0,0,0,0.25);">🍽 ${shortTag}</div>`,
        iconSize: [52, 24],
        iconAnchor: [26, 12],
      });
      L.marker([r.latitude, r.longitude], { icon })
        .bindPopup(`<strong>${r.name}</strong><br/>Prep: ${r.avgPrepMinutes} min • ${r.areaName}`)
        .addTo(layer);
    });

    // 3. Batch Routes & Live Moving Rider Telemetry
    batches.forEach((b, idx) => {
      if (selectedBatchId && b.id !== selectedBatchId) return;
      const color = BATCH_COLORS[idx % BATCH_COLORS.length];
      const stops = b.routeStops || [];
      if (stops.length < 2) return;

      const coords = stops.map((s) => [s.latitude, s.longitude]);
      coords.forEach((c) => bounds.push(c));

      const isDelivered = b.status === 'DELIVERED';
      const isEnRoute = b.status === 'PICKUP_IN_PROGRESS' || b.status === 'AT_CAMPUS_GATE';
      const isMultiOrder = b.orderIdsCsv?.includes(',');

      L.polyline(coords, {
        color,
        weight: selectedBatchId ? 5 : isEnRoute ? 4 : 3,
        opacity: isDelivered ? 0.25 : 0.88,
        dashArray: isMultiOrder ? null : '7 5',
      })
        .bindPopup(
          `<strong>${b.batchCode}</strong> (${b.riderName})<br/>Status: <b>${b.status}</b> (${b.progressPct || 0}%)<br/>${b.pickupSequenceCsv}<br/>Dist: ${b.totalDistanceKm} km • ETA: ${b.expectedGateArrivalStr}`
        )
        .addTo(layer);

      // Live Moving Rider Marker
      if (!isDelivered) {
        const lat = b.liveLat ?? stops[0].latitude;
        const lng = b.liveLng ?? stops[0].longitude;
        const pct = b.progressPct ?? 0;
        const statusChip =
          b.status === 'AT_CAMPUS_GATE'
            ? 'AT GATE'
            : b.status === 'PICKUP_IN_PROGRESS'
            ? `${pct}%`
            : 'READY';
        const rIcon = L.divIcon({
          className: 'custom-rider-pin',
          html: `<div style="background:${color};color:#fff;padding:3px 7px;border-radius:999px;font-size:10px;font-weight:800;border:2px solid #fff;white-space:nowrap;box-shadow:0 3px 10px rgba(0,0,0,0.35);">🛵 ${b.batchCode} · ${statusChip}</div>`,
          iconSize: [108, 24],
          iconAnchor: [54, 12],
        });
        L.marker([lat, lng], { icon: rIcon, zIndexOffset: isEnRoute ? 500 : 100 })
          .bindPopup(
            `<strong>${b.riderName} (${b.batchCode})</strong><br/>Status: ${b.status} (${pct}%)<br/>Dispatches: ${b.dispatchTimeStr || 'TBD'} • Gate ETA: ${b.expectedGateArrivalStr}`
          )
          .addTo(layer);
      }
    });

    const fitKey = `${selectedBatchId || 'ALL'}-${gates.length}-${restaurants.length}`;
    if (bounds.length > 0 && fittedKeyRef.current !== fitKey) {
      map.fitBounds(bounds, { padding: [36, 36], maxZoom: 15 });
      fittedKeyRef.current = fitKey;
    }
  }, [gates, restaurants, batches, selectedBatchId]);

  return (
    <div className="relative overflow-hidden rounded-2xl border border-slate-200 bg-slate-100 shadow-sm">
      <div ref={containerRef} style={{ height, width: '100%' }} />
      <div className="flex flex-wrap items-center gap-3 border-t border-slate-200 bg-white px-4 py-2 text-xs text-slate-600">
        <span className="flex items-center gap-1.5 font-medium">
          <span className="inline-block h-2.5 w-5 rounded bg-[#059669]" /> Coordinated Batch (Solid)
        </span>
        <span className="flex items-center gap-1.5 font-medium">
          <span className="inline-block h-2.5 w-5 rounded border border-dashed border-[#2563EB] bg-blue-100" /> Solo Split Route (Dashed)
        </span>
        <span className="flex items-center gap-1.5 font-medium">
          <span>🛵</span> Live Interpolated Rider Telemetry
        </span>
        <span className="ml-auto text-[11px] text-slate-400">
          Vaddeswaram Campus Corridor (Gate-Permitted Pilot Telemetry)
        </span>
      </div>
    </div>
  );
}
