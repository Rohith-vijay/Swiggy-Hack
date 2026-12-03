import React, { useEffect, useState, useCallback } from 'react';
import { Link } from 'react-router-dom';
import {
  Play,
  RotateCcw,
  BellRing,
  Cpu,
  Truck,
  Package,
  IndianRupee,
  Route,
  AlertCircle,
  ArrowRight,
  Sliders,
  PlusCircle,
  Flame,
  Clock,
} from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';
import { useLivePolling } from '../hooks/useLivePolling';
import CampusRouteMap from '../components/CampusRouteMap';

const STATUS_BADGE = {
  PLANNED: 'bg-slate-100 text-slate-800',
  PICKUP_IN_PROGRESS: 'bg-amber-100 text-amber-900',
  AT_CAMPUS_GATE: 'bg-emerald-100 text-emerald-900',
  DELIVERED: 'bg-slate-200 text-slate-600',
};

export default function OpsDashboardPage() {
  const { gates, simState, triggerRefresh } = useApp();
  const [batchSummary, setBatchSummary] = useState({
    batches: [],
    eligibleOrdersCount: 0,
    coordinatedOrdersCount: 0,
    waitingOrdersCount: 0,
    totalSavingsInr: 0,
    totalDistanceSavedKm: 0,
    splitExplanations: [],
    gateWindowMatrix: [],
  });
  const [orders, setOrders] = useState([]);
  const [restaurants, setRestaurants] = useState([]);
  const [windows, setWindows] = useState([]);
  const [selectedBatchId, setSelectedBatchId] = useState(null);
  const [batchFilter, setBatchFilter] = useState('ALL');
  const [busy, setBusy] = useState(false);
  const [banner, setBanner] = useState('');

  const loadAll = useCallback(async () => {
    const [bRes, oRes, rRes, wRes] = await Promise.all([
      api.getBatches(),
      api.getOrders(),
      api.getRestaurants(),
      api.getWindows('GATE-KL-MAIN'),
    ]);
    setBatchSummary(bRes);
    setOrders(oRes || []);
    setRestaurants(rRes || []);
    setWindows(wRes || []);
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  useLivePolling(loadAll, 1800, true);

  const runAction = async (fn, msg) => {
    setBusy(true);
    setBanner('');
    try {
      await fn();
      await loadAll();
      triggerRefresh();
      setBanner(msg);
    } catch (e) {
      setBanner(`Error: ${e.message}`);
    } finally {
      setBusy(false);
    }
  };

  const batches = batchSummary.batches || [];
  const filteredBatches = batches.filter((b) => {
    if (batchFilter === 'ACTIVE') return b.status !== 'DELIVERED';
    if (batchFilter === 'DELIVERED') return b.status === 'DELIVERED';
    return true;
  });

  const activeCount = batches.filter((b) => b.status === 'PICKUP_IN_PROGRESS' || b.status === 'AT_CAMPUS_GATE').length;
  const deliveredCount = batches.filter((b) => b.status === 'DELIVERED').length;

  return (
    <div className="mx-auto max-w-7xl px-4 py-6 space-y-6">
      {/* Header & Controls */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="font-display text-2xl font-extrabold text-slate-900">
              Gate Windows Live Operations & VRPTW Dispatch Center
            </h1>
            <span className="rounded-full bg-amber-100 px-2.5 py-0.5 text-[11px] font-bold text-amber-800">
              4 Gates · 10 Restaurants · 6 Windows
            </span>
          </div>
          <p className="text-sm text-slate-500">
            Real-time multi-gate order streaming, OR-Tools VRPTW corridor batching, thermal bag dwell enforcement, and live rider GPS interpolation.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          <button
            disabled={busy}
            onClick={() => runAction(() => api.simSpawnWave(), 'Spawned 4-order multi-gate evening wave & re-optimized VRPTW batches.')}
            className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:bg-emerald-700 cursor-pointer"
          >
            <PlusCircle className="h-3.5 w-3.5" /> +Wave (4 Orders)
          </button>
          <button
            disabled={busy}
            onClick={() => runAction(() => api.simKitchenDelay(), 'Injected +15m kitchen prep delay and triggered OR-Tools re-evaluation.')}
            className="inline-flex items-center gap-1.5 rounded-xl bg-amber-600 px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:bg-amber-700 cursor-pointer"
          >
            <Flame className="h-3.5 w-3.5" /> +Kitchen Delay
          </button>
          <button
            disabled={busy}
            onClick={() => runAction(() => api.demoRunKl(), 'Loaded canonical KL University 4-Student Scenario with Google OR-Tools VRPTW.')}
            className="inline-flex items-center gap-1.5 rounded-xl bg-[#FC8019] px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:bg-orange-600 cursor-pointer"
          >
            <Play className="h-3.5 w-3.5" /> 4-Student Scenario
          </button>
          <button
            disabled={busy}
            onClick={() => runAction(() => api.optimizeBatches('auto'), 'Re-ran OR-Tools VRPTW optimization on PLANNED orders.')}
            className="inline-flex items-center gap-1.5 rounded-xl bg-slate-900 px-3.5 py-2 text-xs font-bold text-white hover:bg-slate-800 cursor-pointer"
          >
            <Cpu className="h-3.5 w-3.5" /> OR-Tools Solve
          </button>
          <button
            disabled={busy}
            onClick={() => runAction(() => api.optimizeBatches('fallback'), 'Ran deterministic fallback heuristic solver.')}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3 py-2 text-xs font-bold text-slate-700 hover:bg-slate-100 cursor-pointer"
          >
            Fallback
          </button>
          <button
            disabled={busy}
            onClick={() => runAction(() => api.simReset(), 'Continuous simulation reset to 8:00 PM opening state.')}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3 py-2 text-xs font-bold text-slate-700 hover:bg-slate-100 cursor-pointer"
          >
            <RotateCcw className="h-3.5 w-3.5" /> Reset Sim
          </button>
        </div>
      </div>

      {/* Edge-Case Stress Tests */}
      <div className="rounded-2xl border border-slate-200 bg-white p-3.5 flex flex-wrap items-center gap-2">
        <span className="inline-flex items-center gap-1.5 text-xs font-bold text-slate-700 mr-1">
          <Sliders className="h-3.5 w-3.5 text-[#FC8019]" /> VRPTW Guardrail Stress Tests:
        </span>
        {[
          { id: 'delay-c', label: 'Delay Rest. C (+18m prep)' },
          { id: 'capacity-2', label: 'Rider Capacity = 2' },
          { id: 'non-overlapping-window', label: 'Non-Overlapping Window' },
          { id: 'impossible-window', label: 'Impossible Window (52m prep)' },
          { id: 'extra-order-near-a', label: 'Add 5th Order near Rest. A' },
        ].map((st) => (
          <button
            key={st.id}
            disabled={busy}
            onClick={() => runAction(() => api.demoStressTest(st.id), `Executed stress test: ${st.label}`)}
            className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-1 text-xs font-semibold text-slate-700 hover:border-[#FC8019] hover:text-[#FC8019] transition cursor-pointer"
          >
            {st.label}
          </button>
        ))}
      </div>

      {banner && (
        <div className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-2.5 text-xs font-semibold text-emerald-900">
          {banner}
        </div>
      )}

      {/* KPI Strip */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
        {[
          {
            label: 'Eligible Orders',
            value: batchSummary.eligibleOrdersCount,
            sub: `${batchSummary.coordinatedOrdersCount || 0} multi-order coordinated`,
            icon: Package,
            color: 'text-slate-900',
          },
          {
            label: 'Waiting Assignment',
            value: batchSummary.waitingOrdersCount,
            sub: `Sim Clock ${simState?.simTimeStr || '8:00 PM'}`,
            icon: AlertCircle,
            color: 'text-amber-600',
          },
          {
            label: 'Active Fleet Batches',
            value: batches.length,
            sub: `${activeCount} in-flight • ${deliveredCount} delivered`,
            icon: Truck,
            color: 'text-emerald-600',
          },
          {
            label: 'Distance Saved',
            value: `${batchSummary.totalDistanceSavedKm} km`,
            sub: 'vs solo ASAP trips',
            icon: Route,
            color: 'text-blue-600',
          },
          {
            label: 'Est. Fulfilment Savings',
            value: `₹${batchSummary.totalSavingsInr}`,
            sub: 'Illustrative dispatch model',
            icon: IndianRupee,
            color: 'text-[#FC8019]',
          },
        ].map((k) => (
          <div key={k.label} className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs">
            <div className="flex items-center justify-between text-xs text-slate-500 font-medium">
              <span>{k.label}</span>
              <k.icon className={`h-4 w-4 ${k.color}`} />
            </div>
            <div className={`mt-1 font-display text-2xl font-extrabold ${k.color}`}>{k.value}</div>
            <div className="text-[11px] text-slate-400 mt-0.5">{k.sub}</div>
          </div>
        ))}
      </div>

      {/* Interactive Map + Active Batches */}
      <div className="grid gap-6 lg:grid-cols-[1.25fr_1fr]">
        <div className="space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="font-display text-base font-bold text-slate-900">
              Live KL Campus Route & Rider Telemetry Map
            </h2>
            {selectedBatchId && (
              <button onClick={() => setSelectedBatchId(null)} className="text-xs font-bold text-[#FC8019] cursor-pointer">
                Show All Batches
              </button>
            )}
          </div>
          <CampusRouteMap gates={gates} restaurants={restaurants} batches={batches} selectedBatchId={selectedBatchId} height="460px" />
        </div>

        <div className="space-y-3">
          <div className="flex items-center justify-between gap-2">
            <h2 className="font-display text-base font-bold text-slate-900">
              VRPTW Dispatch Batches ({filteredBatches.length})
            </h2>
            <div className="flex items-center gap-1 rounded-lg bg-slate-100 p-1 text-[11px] font-bold">
              {['ALL', 'ACTIVE', 'DELIVERED'].map((tab) => (
                <button
                  key={tab}
                  onClick={() => setBatchFilter(tab)}
                  className={`rounded-md px-2 py-0.5 cursor-pointer transition ${
                    batchFilter === tab ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-500 hover:text-slate-900'
                  }`}
                >
                  {tab}
                </button>
              ))}
            </div>
          </div>

          {filteredBatches.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-500">
              No batches match filter. Use <strong>+Wave</strong> or the top ticker <strong>Play</strong> button to stream orders.
            </div>
          ) : (
            <div className="space-y-3 max-h-[490px] overflow-y-auto pr-1">
              {filteredBatches.map((b) => {
                const orderCount = b.orderIdsCsv ? b.orderIdsCsv.split(',').length : 0;
                const progress = b.progressPct ?? 0;
                return (
                  <div
                    key={b.id}
                    onClick={() => setSelectedBatchId(selectedBatchId === b.id ? null : b.id)}
                    className={`rounded-2xl border-2 bg-white p-4 shadow-xs transition cursor-pointer ${
                      selectedBatchId === b.id ? 'border-[#FC8019]' : 'border-slate-200 hover:border-slate-300'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2">
                        <span className="rounded-lg bg-slate-900 px-2.5 py-0.5 text-xs font-bold text-white">
                          {b.batchCode}
                        </span>
                        <span className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${STATUS_BADGE[b.status] || 'bg-slate-100 text-slate-700'}`}>
                          {orderCount} order(s) • {b.status}
                        </span>
                      </div>
                      <span className="text-xs font-bold text-emerald-700">
                        ETA {b.expectedGateArrivalStr}
                      </span>
                    </div>

                    {/* Route progress bar */}
                    <div className="mt-2.5 space-y-1">
                      <div className="flex justify-between text-[10px] text-slate-500 font-semibold">
                        <span>Dispatches {b.dispatchTimeStr || 'Scheduled'}</span>
                        <span>{progress}% route complete • Thermal Dwell: {b.bagDwellMinutes || 0}m</span>
                      </div>
                      <div className="h-1.5 w-full rounded-full bg-slate-100 overflow-hidden">
                        <div
                          className={`h-full rounded-full transition-all duration-500 ${
                            b.status === 'DELIVERED' ? 'bg-slate-400' : b.status === 'AT_CAMPUS_GATE' ? 'bg-emerald-500' : 'bg-[#FC8019]'
                          }`}
                          style={{ width: `${Math.max(5, progress)}%` }}
                        />
                      </div>
                    </div>

                    <div className="mt-2 text-xs font-semibold text-slate-800">{b.pickupSequenceCsv}</div>
                    <div className="mt-1 text-[11px] text-slate-500">
                      Students: <strong>{b.studentNamesCsv}</strong> • Rider: <strong>{b.riderName}</strong> (Cap {b.riderCapacity})
                    </div>
                    <p className="mt-2 rounded-lg bg-slate-50 p-2 text-[11px] text-slate-600">
                      {b.groupingRationale}
                    </p>
                    <div className="mt-3 flex items-center justify-between text-xs">
                      <span className="text-slate-500">
                        <strong>{b.totalDistanceKm} km</strong> ({b.totalTravelMinutes}m) • Saved <strong>{b.distanceSavedKm} km</strong> / <strong>₹{b.estimatedSavingsInr}</strong>
                      </span>
                      <Link
                        to={`/ops/batches/${b.id}`}
                        onClick={(e) => e.stopPropagation()}
                        className="inline-flex items-center gap-1 font-bold text-[#FC8019] hover:underline"
                      >
                        Inspect <ArrowRight className="h-3.5 w-3.5" />
                      </Link>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      {/* 4 Gates x 6 Windows Live Demand Matrix */}
      {batchSummary.gateWindowMatrix?.length > 0 && (
        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h3 className="font-display text-base font-bold text-slate-900">
                4 Gates × 6 Time Windows — Live Coordination Density Matrix
              </h3>
              <p className="text-xs text-slate-500">
                Shows independent student orders & active VRPTW batches accumulating across all KL University gates and evening slots.
              </p>
            </div>
            <button
              disabled={busy || batches.length === 0}
              onClick={() => runAction(() => api.demoSimulateArrival(), 'Simulated gate arrival notifications for KL Main Gate!')}
              className="inline-flex items-center gap-1.5 rounded-xl border border-emerald-200 bg-emerald-50 px-3 py-1.5 text-xs font-bold text-emerald-800 hover:bg-emerald-100 disabled:opacity-40 cursor-pointer"
            >
              <BellRing className="h-3.5 w-3.5" /> Trigger Manual Gate Alert
            </button>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs border-collapse">
              <thead>
                <tr className="border-b border-slate-200 text-slate-500">
                  <th className="py-2 pr-3 font-bold">Campus Gate</th>
                  {batchSummary.gateWindowMatrix[0].cells.map((c) => (
                    <th key={c.windowId} className="py-2 px-2 text-center font-semibold whitespace-nowrap">
                      {c.windowLabel}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {batchSummary.gateWindowMatrix.map((row) => (
                  <tr key={row.gateId}>
                    <td className="py-2.5 pr-3 font-bold text-slate-900 whitespace-nowrap">
                      {row.gateName} <span className="text-[10px] font-mono text-slate-400">({row.code})</span>
                    </td>
                    {row.cells.map((cell) => {
                      const bg =
                        cell.orders >= 4
                          ? 'bg-emerald-100 text-emerald-900 border-emerald-300'
                          : cell.orders >= 2
                          ? 'bg-orange-50 text-orange-900 border-orange-200'
                          : cell.orders === 1
                          ? 'bg-blue-50 text-blue-900 border-blue-200'
                          : 'bg-slate-50 text-slate-400 border-slate-100';
                      return (
                        <td key={cell.windowId} className="py-2 px-1.5 text-center">
                          <div className={`rounded-xl border px-2 py-1.5 font-semibold ${bg}`}>
                            <div>{cell.orders} ord</div>
                            <div className="text-[10px] opacity-80">{cell.batches} batch</div>
                          </div>
                        </td>
                      );
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Split & Unfeasible Explanations */}
      {(batchSummary.splitExplanations?.length > 0 || orders.some((o) => o.status === 'UNFEASIBLE_WINDOW')) && (
        <div className="rounded-2xl border border-blue-200 bg-blue-50/70 p-4 space-y-2">
          <h3 className="font-display text-sm font-bold text-blue-950">
            Optimizer Split & Feasibility Explanations (Never Forces Incompatible Orders)
          </h3>
          {batchSummary.splitExplanations?.map((s) => (
            <div key={s.orderId} className="rounded-xl bg-white/90 border border-blue-100 p-3 text-xs text-slate-700">
              <span className="font-bold text-blue-800">{s.studentName} ({s.restaurantName}) [{s.status}]:</span> {s.explanation}
            </div>
          ))}
        </div>
      )}

      {/* Orders & Delivery Windows Tables */}
      <div className="grid gap-6 lg:grid-cols-2">
        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-3">
          <h3 className="font-display text-base font-bold text-slate-900">
            Live Orders Stream ({orders.length})
          </h3>
          <div className="overflow-x-auto max-h-80 overflow-y-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-200 text-slate-500 sticky top-0 bg-white">
                <tr>
                  <th className="py-2">Student</th>
                  <th className="py-2">Gate & Window</th>
                  <th className="py-2">Restaurant</th>
                  <th className="py-2">Batch</th>
                  <th className="py-2">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {[...orders].reverse().map((o) => (
                  <tr key={o.id}>
                    <td className="py-2 font-semibold text-slate-900">{o.studentName}</td>
                    <td className="py-2 text-slate-600">
                      <div className="font-medium text-slate-800">{o.gateName}</div>
                      <div className="text-[10px] text-slate-400">{o.windowLabel || 'ASAP'}</div>
                    </td>
                    <td className="py-2 text-slate-600">{o.restaurantName} ({o.prepTimeMinutes}m)</td>
                    <td className="py-2 font-bold text-[#FC8019]">{o.batchId || '—'}</td>
                    <td className="py-2">
                      <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-bold text-slate-700">
                        {o.status}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-3">
          <h3 className="font-display text-base font-bold text-slate-900 flex items-center gap-2">
            <Clock className="h-4 w-4 text-[#FC8019]" />
            <span>KL Main Gate Windows (Cutoff Relative to {simState?.simTimeStr || '8:00 PM'})</span>
          </h3>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-200 text-slate-500">
                <tr>
                  <th className="py-2">Window</th>
                  <th className="py-2">Demand</th>
                  <th className="py-2">Capacity</th>
                  <th className="py-2">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {windows.map((w) => (
                  <tr key={w.id}>
                    <td className="py-2 font-semibold text-slate-900">{w.label}</td>
                    <td className="py-2 text-slate-700">{w.bookedOrders} orders</td>
                    <td className="py-2 text-slate-500">{w.maxOrders} max</td>
                    <td className="py-2">
                      <span
                        className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${
                          w.feasible === false ? 'bg-slate-100 text-slate-500' : 'bg-emerald-100 text-emerald-800'
                        }`}
                      >
                        {w.feasible === false ? 'Closed / Past Cutoff' : 'Open'}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  );
}
