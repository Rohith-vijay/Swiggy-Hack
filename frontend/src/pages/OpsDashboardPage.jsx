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
  GitCompare,
  Settings,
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

const COMPARE_SCENARIOS = [
  { id: 'LOW_DEMAND', label: 'Low Demand (Sparse)' },
  { id: 'NORMAL', label: 'Normal Evening' },
  { id: 'PEAK_SURGE', label: 'Peak Curfew Surge' },
  { id: 'SUDDEN_SPIKE', label: 'Sudden Break Spike' },
  { id: 'RESTAURANT_DELAY', label: 'Kitchen Delay (+16m)' },
  { id: 'RIDER_SHORTAGE', label: 'Rider Shortage (2 Riders)' },
  { id: 'TRAFFIC_DISRUPTION', label: 'Traffic / Rain (15 km/h)' },
];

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
  const [huddleData, setHuddleData] = useState(null);
  const [selectedGateId, setSelectedGateId] = useState('GATE-KL-MAIN');
  const [selectedBatchId, setSelectedBatchId] = useState(null);
  const [batchFilter, setBatchFilter] = useState('ALL');
  const [busy, setBusy] = useState(false);
  const [banner, setBanner] = useState('');
  const [loadError, setLoadError] = useState('');

  // Mode A vs Mode B Baseline Comparator State
  const [compareScenario, setCompareScenario] = useState('NORMAL');
  const [comparison, setComparison] = useState(null);
  const [comparing, setComparing] = useState(false);

  // Admin & Operational Config State
  const [showConfig, setShowConfig] = useState(false);
  const [opConfig, setOpConfig] = useState({
    windowDurationMinutes: 15,
    maxOrdersPerBatch: 3,
    maxDetourKm: 2.5,
    maxBagDwellMinutes: 20,
    maxRiderWaitMinutes: 12,
    prepBufferMinutes: 3,
    studentDiscountInr: 4.0,
    riderIncentiveInr: 2.0,
  });

  const loadAll = useCallback(async () => {
    try {
      setLoadError('');
      const [bRes, oRes, rRes, wRes, hRes] = await Promise.all([
        api.getBatches(),
        api.getOrders(),
        api.getRestaurants(),
        api.getWindows(selectedGateId),
        api.huddleState().catch(() => null),
      ]);
      setBatchSummary(bRes);
      setOrders(oRes || []);
      setRestaurants(rRes || []);
      setWindows(wRes || []);
      if (hRes) setHuddleData(hRes);
    } catch (e) {
      setLoadError(e.message || 'Could not reach backend API');
    }
  }, [selectedGateId]);

  useEffect(() => {
    loadAll();
    api.getConfig().then(setOpConfig).catch(() => {});
  }, [loadAll]);

  const runComparison = useCallback(async (scen) => {
    setComparing(true);
    try {
      const res = await api.getBaselineComparison(scen);
      setComparison(res);
    } catch {
      // ignore if optimizer offline
    } finally {
      setComparing(false);
    }
  }, []);

  useEffect(() => {
    runComparison(compareScenario);
  }, [compareScenario, runComparison]);

  useLivePolling(loadAll, 2000, true);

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

  const handleSaveConfig = async (e) => {
    e.preventDefault();
    await runAction(async () => {
      const saved = await api.updateConfig(opConfig);
      setOpConfig(saved);
      await api.optimizeBatches('auto');
      await runComparison(compareScenario);
    }, 'Updated operational constraints and re-ran OR-Tools VRPTW + baseline comparison.');
  };

  const batches = batchSummary.batches || [];
  const filteredBatches = batches.filter((b) => {
    if (batchFilter === 'ACTIVE') return b.status !== 'DELIVERED';
    if (batchFilter === 'DELIVERED') return b.status === 'DELIVERED';
    return true;
  });

  const activeCount = batches.filter((b) => b.status === 'PICKUP_IN_PROGRESS' || b.status === 'AT_CAMPUS_GATE').length;
  const deliveredCount = batches.filter((b) => b.status === 'DELIVERED').length;
  const feasibleBatchRate = batches.length === 0
    ? 100
    : Math.round((batches.filter((b) => b.windowFeasible !== false).length * 100) / batches.length);
  const unfeasibleOrdersCount = orders.filter((o) => o.status === 'UNFEASIBLE_WINDOW').length;
  const delayedPrepOrders = orders.filter((o) => o.prepTimeMinutes >= 28);

  return (
    <div className="mx-auto max-w-7xl px-4 py-6 space-y-6">
      {/* Header & Controls */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="font-display text-2xl font-extrabold text-slate-900">
              Swiggy Huddle Windows — Live Operations &amp; Pickup Runs
            </h1>
            <span className="rounded-full bg-amber-100 px-2.5 py-0.5 text-[11px] font-bold text-amber-800">
              Simulated: requires Swiggy dispatch
            </span>
          </div>
          <p className="text-sm text-slate-500">
            Shows hostel mess demand forecasts, active Huddle pools, back-scheduled cooking times, trips saved, and fair rider payouts alongside VRPTW telemetry.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          <button
            disabled={busy}
            onClick={() => runAction(() => api.simSpawnWave(), 'Spawned 3-order wave & re-optimized VRPTW batches.')}
            className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:bg-emerald-700 cursor-pointer"
          >
            <PlusCircle className="h-3.5 w-3.5" /> +Wave Orders
          </button>
          <button
            disabled={busy}
            onClick={() => runAction(() => api.simKitchenDelay(), 'Injected +15m kitchen prep delay and triggered safe OR-Tools re-evaluation.')}
            className="inline-flex items-center gap-1.5 rounded-xl bg-amber-600 px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:bg-amber-700 cursor-pointer"
          >
            <Flame className="h-3.5 w-3.5" /> +Kitchen Delay
          </button>
          <button
            disabled={busy}
            onClick={() => runAction(() => api.demoRunKl(), 'Reset to canonical 4-Student coordination scenario.')}
            className="inline-flex items-center gap-1.5 rounded-xl bg-[#FC8019] px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:bg-orange-600 cursor-pointer"
          >
            <Play className="h-3.5 w-3.5" /> 4-Student Scenario
          </button>
          <button
            disabled={busy}
            onClick={() => runAction(() => api.optimizeBatches('auto'), 'Re-ran OR-Tools VRPTW on PLANNED orders.')}
            className="inline-flex items-center gap-1.5 rounded-xl bg-slate-900 px-3.5 py-2 text-xs font-bold text-white hover:bg-slate-800 cursor-pointer"
          >
            <Cpu className="h-3.5 w-3.5" /> OR-Tools Solve
          </button>
          <button
            disabled={busy}
            onClick={() => setShowConfig((v) => !v)}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3 py-2 text-xs font-bold text-slate-700 hover:bg-slate-100 cursor-pointer"
          >
            <Settings className="h-3.5 w-3.5" /> Constraints Config
          </button>
          <button
            disabled={busy}
            onClick={() => runAction(() => api.simReset(), 'Continuous simulation reset to 8:00 PM.')}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3 py-2 text-xs font-bold text-slate-700 hover:bg-slate-100 cursor-pointer"
          >
            <RotateCcw className="h-3.5 w-3.5" /> Reset Sim
          </button>
        </div>
      </div>

      {/* Admin & Constraints Config Drawer */}
      {showConfig && (
        <form onSubmit={handleSaveConfig} className="rounded-2xl border border-slate-300 bg-white p-4 shadow-sm space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="font-display text-sm font-bold text-slate-900">
              Admin & Operational Constraints Configuration
            </h2>
            <span className="text-[11px] text-slate-500">Applies live to OR-Tools VRPTW & Baseline Comparator</span>
          </div>
          <div className="grid gap-3 sm:grid-cols-4 text-xs">
            {[
              ['maxOrdersPerBatch', 'Max Orders / Rider', 1, 6, 1],
              ['maxDetourKm', 'Max Detour (km)', 0.5, 10, 0.5],
              ['maxBagDwellMinutes', 'Freshness Dwell Cap (min)', 8, 40, 1],
              ['maxRiderWaitMinutes', 'Max Rider Wait (min)', 5, 30, 1],
              ['windowDurationMinutes', 'Window Length (min)', 10, 30, 5],
              ['prepBufferMinutes', 'Pickup Service (min)', 1, 10, 1],
              ['studentDiscountInr', 'Customer Benefit (₹)', 0, 15, 0.5],
              ['riderIncentiveInr', 'Rider Bonus (₹)', 0, 15, 0.5],
            ].map(([key, label, min, max, step]) => (
              <div key={key}>
                <label htmlFor={`cfg-${key}`} className="block font-semibold text-slate-700 mb-1">
                  {label}
                </label>
                <input
                  id={`cfg-${key}`}
                  type="number"
                  min={min}
                  max={max}
                  step={step}
                  value={opConfig[key]}
                  onChange={(e) => setOpConfig((p) => ({ ...p, [key]: Number(e.target.value) }))}
                  className="w-full rounded-lg border border-slate-200 px-2.5 py-1.5 font-semibold"
                />
              </div>
            ))}
          </div>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setShowConfig(false)}
              className="rounded-xl border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-600 cursor-pointer"
            >
              Close
            </button>
            <button
              disabled={busy}
              type="submit"
              className="rounded-xl bg-[#FC8019] px-4 py-1.5 text-xs font-bold text-white cursor-pointer"
            >
              Apply & Re-Optimize
            </button>
          </div>
        </form>
      )}

      {/* Edge-Case Stress Tests */}
      <div className="rounded-2xl border border-slate-200 bg-white p-3.5 flex flex-wrap items-center gap-2">
        <span className="inline-flex items-center gap-1.5 text-xs font-bold text-slate-700 mr-1">
          <Sliders className="h-3.5 w-3.5 text-[#FC8019]" /> Guardrail Stress Scenarios:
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
            onClick={() => runAction(() => api.demoStressTest(st.id), `Executed guardrail scenario: ${st.label}`)}
            className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-1 text-xs font-semibold text-slate-700 hover:border-[#FC8019] hover:text-[#FC8019] transition cursor-pointer"
          >
            {st.label}
          </button>
        ))}
      </div>

      {/* Live Alerts Strip */}
      {(delayedPrepOrders.length > 0 || unfeasibleOrdersCount > 0 || batchSummary.splitExplanations?.length > 0) && (
        <div className="rounded-2xl border border-amber-200 bg-amber-50/90 px-4 py-3 text-xs text-amber-950 flex flex-wrap items-center gap-3">
          <span className="font-bold flex items-center gap-1.5">
            <AlertCircle className="h-4 w-4 text-amber-700" /> Operational Guardrail Alerts:
          </span>
          {delayedPrepOrders.length > 0 && (
            <span className="rounded-full bg-white border border-amber-200 px-2.5 py-0.5 font-semibold">
              {delayedPrepOrders.length} kitchen prep delay(s) (&ge;28m)
            </span>
          )}
          {unfeasibleOrdersCount > 0 && (
            <span className="rounded-full bg-red-100 text-red-800 px-2.5 py-0.5 font-semibold">
              {unfeasibleOrdersCount} unfeasible window fallback(s)
            </span>
          )}
          {batchSummary.splitExplanations?.length > 0 && (
            <span className="rounded-full bg-blue-100 text-blue-800 px-2.5 py-0.5 font-semibold">
              {batchSummary.splitExplanations.length} batch split protection(s)
            </span>
          )}
        </div>
      )}

      {loadError && (
        <div className="rounded-xl border border-red-200 bg-red-50 px-4 py-2.5 text-xs font-semibold text-red-800">
          Backend Connection Warning: {loadError}
        </div>
      )}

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
            sub: `${batchSummary.coordinatedOrdersCount || 0} coordinated · ${orders.length} total`,
            icon: Package,
            color: 'text-slate-900',
          },
          {
            label: 'Window Fulfilment',
            value: `${feasibleBatchRate}%`,
            sub: `${batchSummary.waitingOrdersCount} awaiting assignment`,
            icon: Clock,
            color: 'text-amber-600',
          },
          {
            label: 'Active Fleet Batches',
            value: batches.length,
            sub: `${activeCount} en-route · ${deliveredCount} delivered`,
            icon: Truck,
            color: 'text-emerald-600',
          },
          {
            label: 'Distance Saved',
            value: `${batchSummary.totalDistanceSavedKm} km`,
            sub: `Clock ${simState?.simTimeStr || '8:00 PM'}`,
            icon: Route,
            color: 'text-blue-600',
          },
          {
            label: 'Modeled Session Delta',
            value: `₹${batchSummary.totalSavingsInr}`,
            sub: 'Illustrative simulator output',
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

      {/* Huddle Windows Mess Forecast + Pool Runs + Fair Rider Pay (F4, F8, F9, F11) */}
      {huddleData && (
        <section className="rounded-2xl border border-orange-200 bg-white p-5 shadow-xs space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="font-display text-base font-extrabold text-slate-900">
                Huddle windows
              </h2>
              <p className="text-xs text-slate-500">
                Pool sizes, rider runs and late credits. Dispatch is simulated and all amounts are assumptions.
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                disabled={busy}
                onClick={() => runAction(() => api.huddleTriggerMissed(), 'Late window simulated: credits issued.')}
                className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-1.5 text-xs font-bold text-rose-700 hover:bg-rose-100 cursor-pointer"
              >
                Show a late window
              </button>
              <button
                disabled={busy}
                onClick={() => runAction(() => api.huddleTriggerFallback(), 'Too-small window simulated: normal delivery.')}
                className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-1.5 text-xs font-bold text-amber-800 hover:bg-amber-100 cursor-pointer"
              >
                Show a too-small window
              </button>
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-4 text-xs">
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
              <div className="text-slate-500 font-semibold">Mess Avg Rating (Synthetic)</div>
              <div className="font-display text-xl font-extrabold text-slate-900 mt-0.5">
                {huddleData.messRatings?.length ? `${huddleData.messAverageRating}/5` : 'No votes yet'}
              </div>
              <div className="text-[11px] text-slate-500">Auto-opens at &lt;= {huddleData.messThreshold}/5</div>
            </div>
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
              <div className="text-slate-500 font-semibold">Expected Joins Forecast (Synthetic)</div>
              <div className="font-display text-xl font-extrabold text-[#FC8019] mt-0.5">
                ~{huddleData.expectedJoinsForecast || 0} students
              </div>
              <div className="text-[11px] text-slate-500">Fixed rule of thumb from the mess score</div>
            </div>
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
              <div className="text-slate-500 font-semibold">Trips Saved Across Pools</div>
              <div className="font-display text-xl font-extrabold text-emerald-700 mt-0.5">
                {(huddleData.pools || []).reduce((s, p) => s + (p.pool.tripsSaved || 0), 0)} trips
              </div>
              <div className="text-[11px] text-slate-500">Simulated vs solo per-order rides</div>
            </div>
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
              <div className="text-slate-500 font-semibold">Rider pay (illustrative)</div>
              <div className="font-display text-xl font-extrabold text-blue-700 mt-0.5">
                ₹{(huddleData.pools || []).reduce((s, p) => s + (p.pool.riderPayoutInr || 0), 0)}
              </div>
              <div className="text-[11px] text-slate-500">
                Late credits issued: ₹{(huddleData.pools || []).reduce((s, p) => s + (p.pool.issuedCreditInr || 0), 0)} ·
                fallbacks: {(huddleData.pools || []).filter((p) => p.pool.status === 'FALLBACK').length}
              </div>
            </div>
          </div>

          {(huddleData.pools || []).length > 0 && (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-200 text-slate-500">
                  <tr>
                    <th className="py-2">Window &amp; Gate</th>
                    <th className="py-2">Status</th>
                    <th className="py-2">Pool &amp; Fee</th>
                    <th className="py-2">Cook Start Schedule</th>
                    <th className="py-2">Trips &amp; Rider Pay</th>
                    <th className="py-2">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {huddleData.pools.map((pe) => (
                    <tr key={pe.pool.id}>
                      <td className="py-2.5">
                        <div className="font-bold text-slate-900">{pe.pool.gateName}</div>
                        <div className="text-[11px] text-slate-500">{pe.pool.windowLabel} • {pe.pool.dataSource === 'SWIGGY_MCP_LIVE' ? 'Live Swiggy MCP' : 'Sample data'}</div>
                      </td>
                      <td className="py-2.5">
                        <span className="rounded-full bg-slate-100 px-2.5 py-0.5 font-bold text-slate-800">{pe.pool.status}</span>
                      </td>
                      <td className="py-2.5">
                        <div className="font-bold text-[#FC8019]">{pe.effectiveMembers} members
                          {pe.pool.status !== 'FALLBACK' && pe.members.length > 0 &&
                            ` • ₹${[...new Set(pe.members.map((m) => m.feeInr))].sort((a, b) => a - b).join('–₹')} delivery`}</div>
                        <div className="text-[10px] text-slate-500">{pe.distinctPickups} restaurant(s)</div>
                      </td>
                      <td className="py-2.5">
                        {(pe.cookSchedules || []).length > 0
                          ? pe.cookSchedules.map((c, idx) => (
                              <div key={`${c.restaurant_id}-${idx}`} className="text-[11px] text-emerald-700 font-semibold">
                                {c.restaurant_name}: cook {c.start_cooking_str}
                              </div>
                            ))
                          : <span className="text-slate-400">Pending cutoff</span>}
                      </td>
                      <td className="py-2.5">
                        <div className="font-semibold text-slate-800">
                          Saved {pe.pool.tripsSaved} trips • Rider ₹{pe.pool.riderPayoutInr}
                        </div>
                        <div className="text-[10px] text-slate-500">{pe.pool.payoutBreakdown || pe.pool.fallbackReason || '—'}</div>
                      </td>
                      <td className="py-2.5">
                        {pe.pool.status === 'OPEN' && (
                          <button
                            disabled={busy}
                            onClick={() => runAction(() => api.huddleCutoff(pe.pool.id), 'Cutoff run completed.')}
                            className="rounded-lg bg-slate-900 px-2.5 py-1 text-[11px] font-bold text-white cursor-pointer"
                          >
                            Run Cutoff
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {/* Mode A (Existing-Style Swiggy Baseline) vs Mode B (Gate Windows) Simulator */}
      <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="font-display text-base font-bold text-slate-900 flex items-center gap-2">
              <GitCompare className="h-4 w-4 text-[#FC8019]" />
              <span>Mode A (Existing Reactive Batching Baseline) vs Mode B (Gate Windows) Experiment</span>
            </h2>
            <p className="text-xs text-slate-500">
              Evaluates identical orders, riders, capacities, and traffic across both modes without rigging the baseline.
            </p>
          </div>
          <div className="flex items-center gap-2">
            <label htmlFor="baseline-scenario-select" className="text-xs font-semibold text-slate-600">
              Scenario:
            </label>
            <select
              id="baseline-scenario-select"
              value={compareScenario}
              onChange={(e) => setCompareScenario(e.target.value)}
              className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-bold text-slate-800"
            >
              {COMPARE_SCENARIOS.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        {comparing && !comparison ? (
          <div className="text-xs text-slate-400 py-4">Running baseline vs Gate Windows comparison...</div>
        ) : comparison?.mode_a_existing_batching ? (
          <div className="space-y-3">
            <p className="text-xs text-slate-600 bg-slate-50 rounded-xl px-3 py-2 border border-slate-100 space-y-1">
              <span className="block"><strong>{comparison.scenario}:</strong> {comparison.scenario_description}</span>
              <span className="block text-[11px] text-slate-500">{comparison.baseline_methodology_note}</span>
            </p>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-200 text-slate-500">
                  <tr>
                    <th className="py-2">Metric</th>
                    <th className="py-2">Mode A: Existing Reactive Baseline</th>
                    <th className="py-2">Mode B: Gate Windows</th>
                    <th className="py-2">Delta (B - A)</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {[
                    [
                      'Cost / Order (₹)',
                      `₹${comparison.mode_a_existing_batching.avg_cost_per_order_inr}`,
                      `₹${comparison.mode_b_gate_windows.avg_cost_per_order_inr}`,
                      `${comparison.deltas.cost_diff_inr_per_order > 0 ? '+' : ''}₹${comparison.deltas.cost_diff_inr_per_order}`,
                    ],
                    [
                      'Avg Batch Size',
                      comparison.mode_a_existing_batching.avg_batch_size,
                      comparison.mode_b_gate_windows.avg_batch_size,
                      `${comparison.deltas.batch_size_diff > 0 ? '+' : ''}${comparison.deltas.batch_size_diff}`,
                    ],
                    [
                      'Total Distance (km)',
                      `${comparison.mode_a_existing_batching.total_distance_km} km`,
                      `${comparison.mode_b_gate_windows.total_distance_km} km`,
                      `${comparison.deltas.distance_diff_km > 0 ? '+' : ''}${comparison.deltas.distance_diff_km} km`,
                    ],
                    [
                      'Rider Idle + Gate Wait (min)',
                      `${comparison.mode_a_existing_batching.rider_idle_and_gate_wait_minutes}m`,
                      `${comparison.mode_b_gate_windows.rider_idle_and_gate_wait_minutes}m`,
                      `${comparison.deltas.rider_wait_diff_min > 0 ? '+' : ''}${comparison.deltas.rider_wait_diff_min}m`,
                    ],
                    [
                      'Window / SLA Hit Rate',
                      `${comparison.mode_a_existing_batching.window_fulfilment_pct}%`,
                      `${comparison.mode_b_gate_windows.window_fulfilment_pct}%`,
                      '—',
                    ],
                    [
                      'Avg Wait From Order Placement (min)',
                      `${comparison.mode_a_existing_batching.avg_customer_wait_from_order_minutes}m`,
                      `${comparison.mode_b_gate_windows.avg_customer_wait_from_order_minutes}m`,
                      `${comparison.deltas.customer_wait_from_order_diff_min > 0 ? '+' : ''}${comparison.deltas.customer_wait_from_order_diff_min}m`,
                    ],
                  ].map(([m, a, b, d]) => (
                    <tr key={m}>
                      <td className="py-2 font-semibold text-slate-900">{m}</td>
                      <td className="py-2 text-slate-600">{a}</td>
                      <td className="py-2 font-bold text-slate-900">{b}</td>
                      <td className="py-2 font-mono font-semibold text-[#FC8019]">{d}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="flex flex-wrap gap-2 text-[11px]">
              {(comparison.honest_tradeoffs || []).map((t) => (
                <div key={t} className="rounded-lg bg-amber-50 border border-amber-200 px-3 py-1.5 text-amber-950">
                  {t}
                </div>
              ))}
            </div>
          </div>
        ) : (
          <div className="text-xs text-slate-400">Baseline comparison unavailable (ensure optimizer :8001 is running).</div>
        )}
      </section>

      {/* Interactive Map + Active Batches */}
      <div className="grid gap-6 lg:grid-cols-[1.25fr_1fr]">
        <div className="space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="font-display text-base font-bold text-slate-900">
              Live Campus Corridor & Rider Telemetry Map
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
              No batches match filter. Use <strong>+Wave Orders</strong> or the top ticker <strong>Play</strong> button.
            </div>
          ) : (
            <div className="space-y-3 max-h-[490px] overflow-y-auto pr-1">
              {filteredBatches.map((b) => {
                const orderCount = b.orderIdsCsv ? b.orderIdsCsv.split(',').length : 0;
                const progress = b.progressPct ?? 0;
                return (
                  <div
                    key={b.id}
                    role="button"
                    tabIndex={0}
                    onClick={() => setSelectedBatchId(selectedBatchId === b.id ? null : b.id)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') {
                        e.preventDefault();
                        setSelectedBatchId(selectedBatchId === b.id ? null : b.id);
                      }
                    }}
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

                    <div className="mt-2.5 space-y-1">
                      <div className="flex justify-between text-[10px] text-slate-500 font-semibold">
                        <span>Dispatches {b.dispatchTimeStr || 'Scheduled'}</span>
                        <span>{progress}% complete • Thermal Dwell: {b.bagDwellMinutes || 0}m</span>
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
                      Orders: <strong>{b.studentNamesCsv}</strong> • Rider: <strong>{b.riderName}</strong> (Cap {b.riderCapacity})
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
                Independent orders & active VRPTW batches accumulating across all perimeter gates and evening slots.
              </p>
            </div>
            <button
              disabled={busy || batches.length === 0}
              onClick={() => runAction(() => api.demoSimulateArrival(), 'Simulated arrival notifications for Main Gate batches!')}
              className="inline-flex items-center gap-1.5 rounded-xl border border-emerald-200 bg-emerald-50 px-3 py-1.5 text-xs font-bold text-emerald-800 hover:bg-emerald-100 disabled:opacity-40 cursor-pointer"
            >
              <BellRing className="h-3.5 w-3.5" /> Trigger Manual Gate Alert
            </button>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs border-collapse">
              <thead>
                <tr className="border-b border-slate-200 text-slate-500">
                  <th className="py-2 pr-3 font-bold">Perimeter Gate</th>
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
          {orders.length === 0 ? (
            <div className="py-8 text-center text-xs text-slate-400">No orders in current session.</div>
          ) : (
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
          )}
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="font-display text-base font-bold text-slate-900 flex items-center gap-2">
              <Clock className="h-4 w-4 text-[#FC8019]" />
              <span>Window Capacity & Cutoff ({simState?.simTimeStr || '8:00 PM'})</span>
            </h3>
            <select
              aria-label="Select Gate for Window Capacity Table"
              value={selectedGateId}
              onChange={(e) => setSelectedGateId(e.target.value)}
              className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1 text-xs font-semibold text-slate-800"
            >
              {(gates.length ? gates : [{ id: 'GATE-KL-MAIN', name: 'Main Archway Gate' }]).map((g) => (
                <option key={g.id} value={g.id}>
                  {g.name}
                </option>
              ))}
            </select>
          </div>
          {windows.length === 0 ? (
            <div className="py-8 text-center text-xs text-slate-400">No windows loaded for this gate.</div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-200 text-slate-500">
                  <tr>
                    <th className="py-2">Window</th>
                    <th className="py-2">Demand</th>
                    <th className="py-2">Confidence</th>
                    <th className="py-2">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {windows.map((w) => (
                    <tr key={w.id}>
                      <td className="py-2 font-semibold text-slate-900">{w.label}</td>
                      <td className="py-2 text-slate-700">{w.bookedOrders}/{w.maxOrders} ({w.demandLevel})</td>
                      <td className="py-2 font-semibold text-slate-600">{w.confidence}</td>
                      <td className="py-2">
                        <span
                          className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${
                            w.feasibleForSelection === false ? 'bg-slate-100 text-slate-500' : 'bg-emerald-100 text-emerald-800'
                          }`}
                        >
                          {w.feasibleForSelection === false ? 'Closed / Cutoff' : 'Open'}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
