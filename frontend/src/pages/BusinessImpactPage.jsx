import React, { useEffect, useState, useCallback } from 'react';
import { BarChart3, Info, RefreshCw } from 'lucide-react';
import { api } from '../services/api';
import { useLivePolling } from '../hooks/useLivePolling';

const DEFAULT_ASSUMPTIONS = {
  hostelStudents: 10000,
  monthlyOrders: 16000,
  avgOrderValueInr: 250,
  adoptionRatePct: 30,
  incrementalOrderGrowthPct: 10,
  normalFulfilmentCostInr: 45,
  costReductionPct: 20,
  studentDiscountInr: 4,
  riderIncentiveInr: 2,
  incrementalContributionPerOrderInr: 18,
};

export default function BusinessImpactPage() {
  const [assumptions, setAssumptions] = useState(DEFAULT_ASSUMPTIONS);
  const [data, setData] = useState(null);

  const fetchImpact = useCallback(() => {
    api.getBusinessImpact(assumptions).then(setData).catch(() => {});
  }, [assumptions]);

  useEffect(() => {
    fetchImpact();
  }, [fetchImpact]);

  useLivePolling(fetchImpact, 2500, true);

  const updateField = (key, value) => {
    setAssumptions((prev) => ({ ...prev, [key]: Number(value) }));
  };

  if (!data) {
    return <div className="mx-auto max-w-6xl px-4 py-12 text-center text-sm text-slate-500">Loading financial model...</div>;
  }

  const { actualSessionMetrics: actual, baseProjection: base, scenarios } = data;

  return (
    <div className="mx-auto max-w-7xl px-4 py-6 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-extrabold text-slate-900">
            Business Case & Campus Economics Model
          </h1>
          <p className="text-sm text-slate-500">
            Separates observed prototype session metrics from editable illustrative campus projections.
          </p>
        </div>
        <button
          onClick={() => setAssumptions(DEFAULT_ASSUMPTIONS)}
          className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-xs font-bold text-slate-700 hover:bg-slate-100 cursor-pointer"
        >
          <RefreshCw className="h-3.5 w-3.5" /> Reset Illustrative Assumptions
        </button>
      </div>

      {/* Transparency Disclaimer */}
      <div className="rounded-2xl border border-amber-200 bg-amber-50 p-4 text-xs text-amber-950 flex items-start gap-2.5">
        <Info className="h-4 w-4 text-amber-600 shrink-0 mt-0.5" />
        <div>
          <strong>Model Governance Note:</strong> {data.disclaimer}
        </div>
      </div>

      {/* Section 1: Actual Prototype Session Output */}
      <section className="rounded-2xl border border-emerald-200 bg-white p-5 shadow-xs space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="font-display text-base font-bold text-slate-900">
            1. Actual Prototype Session Data (Live DB + OR-Tools Output)
          </h2>
          <span className="rounded-full bg-emerald-100 px-3 py-0.5 text-[11px] font-bold text-emerald-800">
            Observed in Current Demo
          </span>
        </div>
        <div className="grid gap-3 sm:grid-cols-3 lg:grid-cols-6 text-xs">
          {[
            ['Total Orders', actual.totalOrders],
            ['Adoption Rate', `${actual.adoptionRatePct}%`],
            ['Coordinated Orders', actual.ordersCoordinated],
            ['Avg Batch Size', actual.averageBatchSize],
            ['Est. Session Savings', `₹${actual.estimatedSavingsInr}`],
            ['Swiggy Retained', `₹${actual.swiggyRetainedContributionInr}`],
          ].map(([k, v]) => (
            <div key={k} className="rounded-xl bg-slate-50 border border-slate-100 p-3">
              <div className="text-slate-500">{k}</div>
              <div className="font-display text-lg font-extrabold text-slate-900 mt-0.5">{v}</div>
            </div>
          ))}
        </div>
      </section>

      {/* Section 2: Editable Illustrative Campus Model */}
      <div className="grid gap-6 lg:grid-cols-[380px_1fr]">
        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-4">
          <h2 className="font-display text-base font-bold text-slate-900">
            Editable Illustrative Assumptions
          </h2>
          <div className="space-y-3 text-xs">
            {[
              ['monthlyOrders', 'Monthly Campus Orders', 2000, 40000, 500],
              ['avgOrderValueInr', 'Average Order Value (₹)', 150, 500, 10],
              ['adoptionRatePct', 'Gate Windows Adoption (%)', 5, 70, 1],
              ['normalFulfilmentCostInr', 'Normal Fulfilment Cost / Order (₹)', 25, 80, 1],
              ['costReductionPct', 'Coordinated Cost Reduction (%)', 5, 35, 1],
              ['studentDiscountInr', 'Student Discount / Order (₹)', 0, 10, 0.5],
              ['riderIncentiveInr', 'Rider Incentive / Order (₹)', 0, 8, 0.5],
              ['incrementalOrderGrowthPct', 'Incremental Order Growth (%)', 0, 25, 1],
            ].map(([key, label, min, max, step]) => (
              <div key={key} className="space-y-1">
                <div className="flex justify-between font-semibold text-slate-700">
                  <span>{label}</span>
                  <span className="text-[#FC8019]">{assumptions[key]}</span>
                </div>
                <input
                  id={`assumption-${key}`}
                  name={key}
                  type="range"
                  min={min}
                  max={max}
                  step={step}
                  value={assumptions[key]}
                  onChange={(e) => updateField(key, e.target.value)}
                  className="w-full accent-[#FC8019]"
                />
              </div>
            ))}
          </div>
        </div>

        <div className="space-y-6">
          {/* Base Monthly Output Cards */}
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {[
              ['Monthly Base GOV', `₹${(base.monthlyBaseGovInr / 100000).toFixed(2)} L`, `${base.monthlyBaseOrders.toLocaleString()} orders @ ₹${assumptions.avgOrderValueInr}`],
              ['Coordinated Orders', base.coordinatedOrders.toLocaleString(), `${base.adoptionRatePct}% of monthly volume`],
              ['Saving / Coordinated Order', `₹${base.savingPerCoordinatedOrderInr}`, `₹${base.studentDiscountPerOrderInr} Student + ₹${base.riderIncentivePerOrderInr} Rider + ₹${base.swiggyRetainedPerOrderInr} Swiggy`],
              ['Swiggy Retained Savings', `₹${base.swiggyRetainedContributionFromSavingsInr.toLocaleString()}`, 'From existing orders shifted to Gate Windows'],
              ['Incremental GOV', `₹${(base.incrementalGovInr / 100000).toFixed(2)} L`, `${base.additionalOrdersGenerated.toLocaleString()} new orders (${assumptions.incrementalOrderGrowthPct}% growth)`],
              ['Combined Swiggy Contribution', `₹${base.combinedSwiggyIncrementalContributionInr.toLocaleString()}`, 'Retained savings + incremental order contribution (no double-count)'],
            ].map(([title, val, sub]) => (
              <div key={title} className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs">
                <div className="text-xs font-semibold text-slate-500">{title}</div>
                <div className="font-display text-xl font-extrabold text-slate-900 mt-1">{val}</div>
                <div className="text-[11px] text-slate-400 mt-1">{sub}</div>
              </div>
            ))}
          </div>

          {/* Low / Base / High Sensitivity Table */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-3">
            <h3 className="font-display text-base font-bold text-slate-900 flex items-center gap-2">
              <BarChart3 className="h-4 w-4 text-[#FC8019]" /> Low / Base / High Sensitivity Scenarios (Illustrative)
            </h3>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-200 text-slate-500">
                  <tr>
                    <th className="py-2">Scenario</th>
                    <th className="py-2">Adoption</th>
                    <th className="py-2">Coordinated Orders</th>
                    <th className="py-2">Student Discounts</th>
                    <th className="py-2">Rider Incentives</th>
                    <th className="py-2">Swiggy Retained</th>
                    <th className="py-2">Incremental GOV</th>
                    <th className="py-2">Total Contribution</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {scenarios.map((s) => (
                    <tr key={s.scenarioName} className={s.scenarioName.includes('Base') ? 'bg-orange-50/40 font-semibold' : ''}>
                      <td className="py-2.5 text-slate-900">{s.scenarioName}</td>
                      <td className="py-2.5">{s.adoptionRatePct.toFixed(1)}%</td>
                      <td className="py-2.5">{s.coordinatedOrders.toLocaleString()}</td>
                      <td className="py-2.5">₹{s.totalStudentDiscountsInr.toLocaleString()}</td>
                      <td className="py-2.5">₹{s.totalRiderIncentivesInr.toLocaleString()}</td>
                      <td className="py-2.5 text-emerald-700">₹{s.swiggyRetainedContributionFromSavingsInr.toLocaleString()}</td>
                      <td className="py-2.5">₹{s.incrementalGovInr.toLocaleString()}</td>
                      <td className="py-2.5 font-extrabold text-[#FC8019]">₹{s.combinedSwiggyIncrementalContributionInr.toLocaleString()}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
