import React, { useEffect, useState, useCallback } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, Clock, MapPin, Navigation, Truck, AlertCircle } from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';
import CampusRouteMap from '../components/CampusRouteMap';

export default function BatchDetailPage() {
  const { id } = useParams();
  const { gates, triggerRefresh } = useApp();
  const [data, setData] = useState(null);
  const [restaurants, setRestaurants] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    try {
      setError('');
      const [bRes, rRes] = await Promise.all([api.getBatch(id), api.getRestaurants()]);
      setData(bRes);
      setRestaurants(rRes || []);
    } catch (e) {
      setError(e.message || 'Batch not found');
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    setLoading(true);
    load();
  }, [load]);

  const advance = async (status) => {
    setBusy(true);
    setError('');
    try {
      await api.updateBatchStatus(id, status);
      await load();
      triggerRefresh();
    } catch (e) {
      setError(e.message || 'Could not update batch status');
    } finally {
      setBusy(false);
    }
  };

  if (loading) {
    return <div className="mx-auto max-w-5xl px-4 py-12 text-center text-sm text-slate-500">Loading batch details...</div>;
  }

  if (error || !data?.batch) {
    return (
      <div className="mx-auto max-w-4xl px-4 py-12 text-center space-y-3">
        <div className="inline-flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700 font-semibold">
          <AlertCircle className="h-4 w-4" />
          <span>{error || `Batch ${id} not found`}</span>
        </div>
        <div>
          <Link to="/ops" className="text-xs font-bold text-[#FC8019] hover:underline">
            ← Back to Operations Dashboard
          </Link>
        </div>
      </div>
    );
  }

  const { batch, orders } = data;
  const isDelivered = batch.status === 'DELIVERED';
  const isAtGate = batch.status === 'AT_CAMPUS_GATE';

  return (
    <div className="mx-auto max-w-6xl px-4 py-6 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <Link to="/ops" aria-label="Back to Operations Dashboard" className="rounded-xl border border-slate-200 bg-white p-2 hover:bg-slate-100">
            <ArrowLeft className="h-4 w-4" />
          </Link>
          <div>
            <div className="flex items-center gap-2">
              <h1 className="font-display text-2xl font-extrabold text-slate-900">{batch.batchCode} Route & Inspection</h1>
              <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-xs font-bold text-emerald-800">{batch.status}</span>
            </div>
            <p className="text-xs text-slate-500">
              {batch.gateName} • Window {batch.windowLabel} • Dispatches {batch.dispatchTimeStr} • Solver: {batch.solverUsed}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap gap-2">
          <button
            disabled={busy || batch.status !== 'PLANNED'}
            onClick={() => advance('PICKUP_IN_PROGRESS')}
            className="rounded-xl bg-slate-900 px-3.5 py-2 text-xs font-bold text-white disabled:opacity-40 cursor-pointer"
          >
            1. Start Pickups
          </button>
          <button
            disabled={busy || isAtGate || isDelivered}
            onClick={() => advance('AT_CAMPUS_GATE')}
            className="rounded-xl bg-[#FC8019] px-3.5 py-2 text-xs font-bold text-white disabled:opacity-40 cursor-pointer"
          >
            2. Arrive at Gate (Notify)
          </button>
          <button
            disabled={busy || isDelivered}
            onClick={() => advance('DELIVERED')}
            className="rounded-xl bg-emerald-600 px-3.5 py-2 text-xs font-bold text-white disabled:opacity-40 cursor-pointer"
          >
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
                    <span className="font-semibold text-[#FC8019]">
                      {s.arrivalTimeStr} → {s.departureTimeStr}
                    </span>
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
        </div>
      </div>

      {/* Cost, Freshness & Orders Breakdown */}
      <div className="grid gap-4 md:grid-cols-4">
        <div className="rounded-2xl border border-slate-200 bg-white p-4 text-xs">
          <div className="text-slate-500 flex items-center gap-1"><Truck className="h-3.5 w-3.5" /> Assigned Rider</div>
          <div className="font-bold text-sm text-slate-900 mt-1">{batch.riderName}</div>
          <div className="text-slate-500">Capacity: {batch.riderCapacity} orders</div>
        </div>
        <div className="rounded-2xl border border-slate-200 bg-white p-4 text-xs">
          <div className="text-slate-500 flex items-center gap-1"><Clock className="h-3.5 w-3.5" /> Window & Thermal Dwell</div>
          <div className="font-bold text-sm text-emerald-700 mt-1">
            Arrives {batch.expectedGateArrivalStr} ({batch.windowFeasible ? 'On-Window' : 'Late'})
          </div>
          <div className="text-slate-500">Bag Dwell: {batch.bagDwellMinutes || 0}m • Travel: {batch.totalTravelMinutes}m</div>
        </div>
        <div className="rounded-2xl border border-slate-200 bg-white p-4 text-xs">
          <div className="text-slate-500 flex items-center gap-1"><MapPin className="h-3.5 w-3.5" /> Distance vs Solo</div>
          <div className="font-bold text-sm text-slate-900 mt-1">{batch.totalDistanceKm} km vs {batch.baselineSoloDistanceKm} km</div>
          <div className="text-emerald-700 font-semibold">Saved {batch.distanceSavedKm} km</div>
        </div>
        <div className="rounded-2xl border border-slate-200 bg-white p-4 text-xs">
          <div className="text-slate-500 flex items-center gap-1"><CheckCircle2 className="h-3.5 w-3.5" /> Savings Split (Illustrative)</div>
          <div className="font-bold text-sm text-[#FC8019] mt-1">₹{batch.estimatedSavingsInr} saved</div>
          <div className="text-slate-500">Student ₹{batch.studentDiscountsInr} • Rider ₹{batch.riderIncentiveInr} • Swiggy ₹{batch.swiggyRetainedSavingsInr}</div>
        </div>
      </div>

      <div className="rounded-2xl border border-slate-200 bg-white p-5 space-y-2">
        <h3 className="font-display text-sm font-bold text-slate-900">Orders in This Batch ({orders.length})</h3>
        <div className="grid gap-3 md:grid-cols-3 text-xs">
          {orders.map((o) => (
            <div key={o.id} className="rounded-xl border border-slate-200 p-3">
              <div className="font-bold text-slate-900">{o.studentName} — {o.restaurantName}</div>
              <div className="text-slate-500 mt-0.5">Prep: {o.prepTimeMinutes}m • Fee: ₹{o.deliveryFeeInr} • {o.status}</div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
