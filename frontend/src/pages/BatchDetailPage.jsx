import React, { useEffect, useState, useCallback } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, Clock, MapPin, Navigation, Truck } from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';
import CampusRouteMap from '../components/CampusRouteMap';

export default function BatchDetailPage() {
  const { id } = useParams();
  const { gates, triggerRefresh } = useApp();
  const [data, setData] = useState(null);
  const [restaurants, setRestaurants] = useState([]);

  const load = useCallback(async () => {
    const [bRes, rRes] = await Promise.all([api.getBatch(id), api.getRestaurants()]);
    setData(bRes);
    setRestaurants(rRes || []);
  }, [id]);

  useEffect(() => {
    load();
  }, [load]);

  const advance = async (status) => {
    await api.updateBatchStatus(id, status);
    await load();
    triggerRefresh();
  };

  if (!data?.batch) {
    return <div className="mx-auto max-w-5xl px-4 py-12 text-center text-sm text-slate-500">Loading batch details...</div>;
  }

  const { batch, orders } = data;

  return (
    <div className="mx-auto max-w-6xl px-4 py-6 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <Link to="/ops" className="rounded-xl border border-slate-200 bg-white p-2 hover:bg-slate-100">
            <ArrowLeft className="h-4 w-4" />
          </Link>
          <div>
            <div className="flex items-center gap-2">
              <h1 className="font-display text-2xl font-extrabold text-slate-900">{batch.batchCode} Route & Inspection</h1>
              <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-xs font-bold text-emerald-800">{batch.status}</span>
            </div>
            <p className="text-xs text-slate-500">
              {batch.gateName} • Window {batch.windowLabel} • Solver: {batch.solverUsed}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap gap-2">
          <button onClick={() => advance('PICKUP_IN_PROGRESS')} className="rounded-xl bg-slate-900 px-3.5 py-2 text-xs font-bold text-white cursor-pointer">
            1. Start Pickups
          </button>
          <button onClick={() => advance('AT_CAMPUS_GATE')} className="rounded-xl bg-[#FC8019] px-3.5 py-2 text-xs font-bold text-white cursor-pointer">
            2. Arrive at Gate (Notify)
          </button>
          <button onClick={() => advance('DELIVERED')} className="rounded-xl bg-emerald-600 px-3.5 py-2 text-xs font-bold text-white cursor-pointer">
            3. Mark Delivered
          </button>
        </div>
      </div>

      <div className="rounded-2xl border border-emerald-200 bg-emerald-50/70 p-4 text-sm text-emerald-950">
        <strong>Why These Orders Were Grouped / Routed:</strong> {batch.groupingRationale}
      </div>

      <div className="grid gap-6 lg:grid-cols-[1.15fr_1fr]">
        <CampusRouteMap gates={gates} restaurants={restaurants} batches={[batch]} selectedBatchId={batch.id} height="400px" />

        <div className="rounded-2xl border border-slate-200 bg-white p-5 space-y-4">
          <h2 className="font-display text-base font-bold text-slate-900 flex items-center gap-2">
            <Navigation className="h-4 w-4 text-[#FC8019]" /> Stop-by-Stop Timeline
          </h2>
          <div className="space-y-3">
            {(batch.routeStops || []).map((s) => (
              <div key={s.sequenceNum} className="flex items-start gap-3 rounded-xl border border-slate-100 bg-slate-50 p-3">
                <div className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-slate-900 text-xs font-bold text-white">
                  {s.sequenceNum}
                </div>
                <div className="flex-1 text-xs">
                  <div className="flex items-center justify-between">
                    <span className="font-bold text-slate-900">{s.locationName}</span>
                    <span className="font-semibold text-[#FC8019]">{s.arrivalTimeStr} → {s.departureTimeStr}</span>
                  </div>
                  <div className="text-slate-500 mt-0.5">
                    Type: {s.stopType} • Leg: {s.legDistanceKm} km • Cumulative: {s.cumulativeDistanceKm} km • Wait: {s.waitMinutes}m
                  </div>
                  {s.studentNamesCsv && (
                    <div className="mt-1 text-[11px] font-semibold text-emerald-700">Orders: {s.studentNamesCsv}</div>
                  )}
                </div>
              </div>
            ))}
          </div>

          <div className="grid grid-cols-3 gap-2 border-t border-slate-200 pt-3 text-center text-xs">
            <div className="rounded-xl bg-slate-50 p-2.5">
              <div className="text-slate-500">Optimized Dist</div>
              <div className="font-extrabold text-slate-900">{batch.totalDistanceKm} km</div>
            </div>
            <div className="rounded-xl bg-slate-50 p-2.5">
              <div className="text-slate-500">Solo Baseline</div>
              <div className="font-extrabold text-slate-900">{batch.baselineSoloDistanceKm} km</div>
            </div>
            <div className="rounded-xl bg-emerald-50 p-2.5">
              <div className="text-emerald-700">Est. Savings</div>
              <div className="font-extrabold text-emerald-700">₹{batch.estimatedSavingsInr}</div>
            </div>
          </div>
        </div>
      </div>

      <div className="rounded-2xl border border-slate-200 bg-white p-5 space-y-3">
        <h3 className="font-display text-base font-bold text-slate-900">Orders in {batch.batchCode} ({orders.length})</h3>
        <div className="grid gap-3 md:grid-cols-3">
          {orders.map((o) => (
            <div key={o.id} className="rounded-xl border border-slate-200 p-3 text-xs space-y-1">
              <div className="flex justify-between font-bold text-slate-900">
                <span>{o.studentName}</span>
                <span className="text-emerald-700">{o.status}</span>
              </div>
              <div className="text-slate-600">{o.restaurantName}</div>
              <div className="text-slate-500">Payable: ₹{o.totalPayableInr} (Discount: ₹{o.studentDiscountInr})</div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
