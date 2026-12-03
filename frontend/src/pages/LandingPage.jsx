import React from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { motion } from 'framer-motion';
import {
  ArrowRight,
  Clock,
  MapPin,
  Sparkles,
  Truck,
  BarChart3,
  ShieldAlert,
  CheckCircle2,
  GitBranch,
  Play,
} from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';

export default function LandingPage() {
  const navigate = useNavigate();
  const { triggerRefresh, simState } = useApp();

  const handleLaunchDemo = async () => {
    await api.demoRunKl();
    triggerRefresh();
    navigate('/ops');
  };

  const handleStartLiveSim = async () => {
    await api.simStart();
    triggerRefresh();
    navigate('/ops');
  };

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 space-y-10">
      {/* Hero */}
      <motion.section
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-slate-900 via-slate-900 to-orange-950 p-8 md:p-12 text-white shadow-xl"
      >
        <div className="relative z-10 max-w-3xl space-y-5">
          <div className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3.5 py-1 text-xs font-semibold text-orange-300 backdrop-blur border border-white/15">
            <Sparkles className="h-3.5 w-3.5" />
            <span>Swiggy Food for Thought 2.0 (2026–27) • Campus Logistics Proposal</span>
          </div>
          <h1 className="font-display text-3xl md:text-5xl font-extrabold tracking-tight leading-tight">
            Gate Windows: AI-Coordinated Campus Delivery Without Shared Carts
          </h1>
          <p className="text-base md:text-lg text-slate-300 leading-relaxed">
            Restricted Indian college campuses force riders to wait at perimeter gates and run duplicate solo trips.
            Gate Windows lets students order independently from <span className="text-white font-semibold">different restaurants</span>,
            pick a campus gate and 15-minute window, and lets a VRPTW engine batch compatible orders into one feasible route.
          </p>

          <div className="flex flex-wrap gap-3 pt-2">
            <button
              onClick={handleStartLiveSim}
              className="inline-flex items-center gap-2 rounded-xl bg-[#FC8019] px-5 py-3 text-sm font-bold text-white shadow-lg hover:bg-orange-500 transition cursor-pointer"
            >
              <Play className="h-4 w-4" />
              <span>Start Live Campus Sim ({simState?.simTimeStr || '8:00 PM'})</span>
            </button>
            <button
              onClick={handleLaunchDemo}
              className="inline-flex items-center gap-2 rounded-xl bg-white/10 px-5 py-3 text-sm font-bold text-white hover:bg-white/20 border border-white/15 transition cursor-pointer"
            >
              <span>Run 4-Student Scenario</span>
            </button>
            <Link
              to="/student"
              className="inline-flex items-center gap-2 rounded-xl bg-white/10 px-5 py-3 text-sm font-bold text-white hover:bg-white/20 border border-white/15 transition"
            >
              <span>Open Student App</span>
              <ArrowRight className="h-4 w-4" />
            </Link>
            <Link
              to="/business"
              className="inline-flex items-center gap-2 rounded-xl bg-emerald-500/20 px-5 py-3 text-sm font-bold text-emerald-200 hover:bg-emerald-500/30 border border-emerald-400/30 transition"
            >
              <BarChart3 className="h-4 w-4" />
              <span>Business Case Model</span>
            </Link>
          </div>

          {simState && (
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 pt-3 border-t border-white/10 text-xs">
              <div className="rounded-xl bg-white/5 px-3 py-2 border border-white/10">
                <div className="text-slate-400">Campus Sim Clock</div>
                <div className="font-mono font-bold text-white text-sm">{simState.simTimeStr}</div>
              </div>
              <div className="rounded-xl bg-white/5 px-3 py-2 border border-white/10">
                <div className="text-slate-400">Live Orders Streamed</div>
                <div className="font-display font-bold text-orange-300 text-sm">{simState.totalOrders} orders</div>
              </div>
              <div className="rounded-xl bg-white/5 px-3 py-2 border border-white/10">
                <div className="text-slate-400">Active VRPTW Batches</div>
                <div className="font-display font-bold text-emerald-300 text-sm">{simState.totalBatches} batches</div>
              </div>
              <div className="rounded-xl bg-white/5 px-3 py-2 border border-white/10">
                <div className="text-slate-400">Engine Mode</div>
                <div className="font-semibold text-white text-sm">{simState.running ? 'LIVE STREAMING' : 'PAUSED'}</div>
              </div>
            </div>
          )}
        </div>
      </motion.section>

      {/* Problem Hypotheses */}
      <section className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="font-display text-xl font-bold text-slate-900">Campus Problem Hypotheses to Validate</h2>
            <p className="text-sm text-slate-500">
              Framed as testable hypotheses for restricted campuses like KL University (not pre-assumed as verified facts).
            </p>
          </div>
          <span className="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-600">
            Independent Orders • No Group Cart Required
          </span>
        </div>

        <div className="grid gap-4 md:grid-cols-3">
          {[
            {
              who: 'Hostel Students',
              icon: Clock,
              color: 'text-orange-600 bg-orange-50',
              points: [
                'Unpredictable ASAP arrival times vs hostel curfews',
                'Gate-only collection requires walking down when rider arrives',
                'Higher per-order delivery charges on frequent solo meals',
              ],
            },
            {
              who: 'Delivery Partners',
              icon: Truck,
              color: 'text-blue-600 bg-blue-50',
              points: [
                'Unproductive wait time at campus gates waiting for students',
                'Repeated back-and-forth trips to the exact same gate',
                'Missed earning efficiency during peak dinner windows',
              ],
            },
            {
              who: 'Swiggy Fulfilment',
              icon: GitBranch,
              color: 'text-emerald-600 bg-emerald-50',
              points: [
                'Parallel solo trips to identical campus perimeter coordinates',
                'Coordination opportunity uncaptured by pure ASAP dispatch',
                'Avoidable fulfilment cost that can fund discounts + incentives',
              ],
            },
          ].map((card) => (
            <div key={card.who} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex items-center gap-3 mb-3">
                <div className={`rounded-xl p-2.5 ${card.color}`}>
                  <card.icon className="h-5 w-5" />
                </div>
                <h3 className="font-display font-bold text-slate-900">{card.who}</h3>
              </div>
              <ul className="space-y-2 text-sm text-slate-600">
                {card.points.map((p) => (
                  <li key={p} className="flex items-start gap-2">
                    <span className="mt-1.5 h-1.5 w-1.5 rounded-full bg-slate-400 shrink-0" />
                    <span>{p}</span>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>
      </section>

      {/* Scenario Walkthrough */}
      <section className="rounded-3xl border border-slate-200 bg-white p-6 md:p-8 shadow-sm space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <h2 className="font-display text-xl font-bold text-slate-900">
              How Gate Windows Works: The KL University 4-Student Scenario
            </h2>
            <p className="text-sm text-slate-500">
              All four students independently pick <span className="font-semibold text-slate-700">KL University Main Gate</span> &{' '}
              <span className="font-semibold text-slate-700">8:30 PM–8:45 PM</span>.
            </p>
          </div>
          <Link to="/ops" className="text-sm font-bold text-[#FC8019] hover:underline flex items-center gap-1">
            <span>Inspect Live Route Map</span>
            <ArrowRight className="h-4 w-4" />
          </Link>
        </div>

        <div className="grid gap-4 md:grid-cols-4">
          {[
            { name: 'Rohith', rest: 'Restaurant A — Royal Spice Biryani', item: 'Chicken Dum Biryani', badge: 'BATCH 1', color: 'border-emerald-200 bg-emerald-50/50' },
            { name: 'Mobina', rest: 'Restaurant B — Crust & Fire Pizza', item: 'Farmhouse Pizza', badge: 'BATCH 1', color: 'border-emerald-200 bg-emerald-50/50' },
            { name: 'Sneha', rest: 'Restaurant C — Wok Express Noodles', item: 'Hakka Noodles', badge: 'BATCH 1', color: 'border-emerald-200 bg-emerald-50/50' },
            { name: 'Meghana', rest: 'Restaurant D — Burger Barn', item: 'Smash Burger Combo', badge: 'BATCH 2 (Split)', color: 'border-blue-200 bg-blue-50/50' },
          ].map((s) => (
            <div key={s.name} className={`rounded-2xl border p-4 ${s.color}`}>
              <div className="flex items-center justify-between mb-2">
                <span className="font-bold text-slate-900">{s.name}</span>
                <span className={`rounded-full px-2 py-0.5 text-[11px] font-bold ${
                  s.badge.includes('1') ? 'bg-emerald-600 text-white' : 'bg-blue-600 text-white'
                }`}>
                  {s.badge}
                </span>
              </div>
              <p className="text-xs font-semibold text-slate-700">{s.rest}</p>
              <p className="text-xs text-slate-500 mt-1">{s.item}</p>
            </div>
          ))}
        </div>

        <div className="grid gap-4 md:grid-cols-2">
          <div className="rounded-2xl border border-emerald-200 bg-emerald-50/40 p-4">
            <div className="flex items-center gap-2 text-emerald-800 font-bold text-sm mb-1">
              <CheckCircle2 className="h-4 w-4" />
              <span>BATCH 1: Restaurant A → Restaurant B → Restaurant C → KL University Main Gate</span>
            </div>
            <p className="text-xs text-emerald-900/80">
              Restaurants A, B, and C lie along the Tadepalli–Vaddeswaram corridor with compatible prep times (14–18 min).
              Google OR-Tools VRPTW assigns one rider, saving distance & fulfilment cost and triggering a coordinated gate arrival alert.
            </p>
          </div>

          <div className="rounded-2xl border border-blue-200 bg-blue-50/40 p-4">
            <div className="flex items-center gap-2 text-blue-800 font-bold text-sm mb-1">
              <ShieldAlert className="h-4 w-4" />
              <span>BATCH 2: Restaurant D → KL University Main Gate (Never Forced!)</span>
            </div>
            <p className="text-xs text-blue-900/80">
              Restaurant D is off-corridor on Mangalagiri East Bypass and adds excessive detour.
              The solver refuses to force Meghana into Batch 1, routing her cleanly in Batch 2 to protect arrival windows.
            </p>
          </div>
        </div>
      </section>

      {/* Architecture & MCP Transparency */}
      <section className="grid gap-4 md:grid-cols-2">
        <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm space-y-3">
          <h3 className="font-display font-bold text-slate-900 flex items-center gap-2">
            <MapPin className="h-5 w-5 text-[#FC8019]" />
            <span>Four Interconnected Experiences</span>
          </h3>
          <div className="grid grid-cols-2 gap-2.5 text-sm">
            <Link to="/student" className="rounded-xl border border-slate-200 p-3 hover:border-[#FC8019] transition">
              <div className="font-bold text-slate-900">1. Student App</div>
              <div className="text-xs text-slate-500">Mobile-first discovery, gate & window checkout</div>
            </Link>
            <Link to="/ops" className="rounded-xl border border-slate-200 p-3 hover:border-[#FC8019] transition">
              <div className="font-bold text-slate-900">2. VRPTW Engine</div>
              <div className="text-xs text-slate-500">OR-Tools Python FastAPI + Java fallback</div>
            </Link>
            <Link to="/ops" className="rounded-xl border border-slate-200 p-3 hover:border-[#FC8019] transition">
              <div className="font-bold text-slate-900">3. Ops Dashboard</div>
              <div className="text-xs text-slate-500">Live map, batch rationale, stress tests</div>
            </Link>
            <Link to="/business" className="rounded-xl border border-slate-200 p-3 hover:border-[#FC8019] transition">
              <div className="font-bold text-slate-900">4. Business Impact</div>
              <div className="text-xs text-slate-500">Editable campus economics & scenarios</div>
            </Link>
          </div>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm space-y-3">
          <h3 className="font-display font-bold text-slate-900">Real Swiggy MCP vs Simulated Prototype Boundary</h3>
          <p className="text-xs text-slate-600 leading-relaxed">
            Built against the official Swiggy Food MCP spec (<code className="bg-slate-100 px-1 rounded">POST https://mcp.swiggy.com/food</code>, OAuth 2.1 PKCE).
            Individual restaurant discovery, menus, cart, coupons, and explicit-confirmation ordering connect to real Swiggy MCP when authenticated.
            Cross-user pooling, scheduled gate windows, VRPTW batching, rider telemetry, and gate notifications are transparently simulated by our prototype backend.
          </p>
          <Link to="/mcp" className="inline-flex items-center gap-1.5 text-xs font-bold text-[#FC8019] hover:underline">
            <span>Inspect Swiggy MCP Capability Matrix & OAuth Console</span>
            <ArrowRight className="h-3.5 w-3.5" />
          </Link>
        </div>
      </section>
    </div>
  );
}
