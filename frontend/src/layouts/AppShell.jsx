import React from 'react';
import { Play, Pause, FastForward, Plus, RotateCcw, Clock, Activity, AlertTriangle } from 'lucide-react';
import Navbar from '../components/Navbar';
import { useApp } from '../context/AppContext';
import { api } from '../services/api';

export default function AppShell({ children }) {
  const { simState, setSimState, triggerRefresh } = useApp();

  const handleToggle = async () => {
    const res = simState.running ? await api.simPause() : await api.simStart();
    setSimState(res);
    triggerRefresh();
  };

  const handleSpeed = async (spd) => {
    const res = await api.simSpeed(spd);
    setSimState(res);
  };

  const handleAction = async (fn) => {
    const res = await fn();
    setSimState(res);
    triggerRefresh();
  };

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col">
      <Navbar />

      {/* Persistent Global Live Campus Simulation Bar */}
      <div className="border-b border-slate-800 bg-slate-900 text-white">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-2 px-4 py-1.5 text-xs">
          <div className="flex items-center gap-3 min-w-0">
            <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 font-bold ${
              simState.running ? 'bg-emerald-500/20 text-emerald-300 border border-emerald-500/40' : 'bg-slate-700 text-slate-300'
            }`}>
              <span className={`h-2 w-2 rounded-full ${simState.running ? 'bg-emerald-400 animate-pulse' : 'bg-slate-400'}`} />
              {simState.running ? 'LIVE CAMPUS SIM' : 'SIM PAUSED'}
            </span>

            <span className="inline-flex items-center gap-1 font-display font-extrabold text-orange-300 text-sm">
              <Clock className="h-3.5 w-3.5" />
              {simState.simTimeStr}
            </span>

            <span className="hidden sm:inline text-slate-400">|</span>

            <span className="hidden md:inline-flex items-center gap-1.5 text-slate-300 truncate max-w-md" title={simState.lastEventMessage}>
              <Activity className="h-3.5 w-3.5 text-[#FC8019] shrink-0" />
              <span className="truncate">{simState.lastEventMessage}</span>
            </span>
          </div>

          <div className="flex flex-wrap items-center gap-1.5">
            <span className="hidden sm:inline rounded bg-slate-800 px-2 py-0.5 text-[11px] font-semibold text-slate-300">
              {simState.totalOrders} orders • {simState.totalBatches} batches
            </span>

            <button
              onClick={handleToggle}
              className={`inline-flex items-center gap-1 rounded-lg px-2.5 py-1 font-bold transition cursor-pointer ${
                simState.running ? 'bg-amber-500 text-slate-950 hover:bg-amber-400' : 'bg-emerald-500 text-slate-950 hover:bg-emerald-400'
              }`}
            >
              {simState.running ? <Pause className="h-3 w-3" /> : <Play className="h-3 w-3" />}
              <span>{simState.running ? 'Pause' : 'Run Live'}</span>
            </button>

            <div className="inline-flex rounded-lg bg-slate-800 p-0.5">
              {[1, 2, 5].map((spd) => (
                <button
                  key={spd}
                  onClick={() => handleSpeed(spd)}
                  className={`rounded-md px-1.5 py-0.5 text-[11px] font-bold transition cursor-pointer ${
                    simState.speed === spd ? 'bg-[#FC8019] text-white' : 'text-slate-400 hover:text-white'
                  }`}
                >
                  {spd}x
                </button>
              ))}
            </div>

            <button
              onClick={() => handleAction(() => api.simTick(2))}
              className="inline-flex items-center gap-1 rounded-lg bg-slate-800 px-2 py-1 font-semibold text-slate-200 hover:bg-slate-700 cursor-pointer"
              title="Advance simulation clock by +2 minutes"
            >
              <FastForward className="h-3 w-3" /> +2m
            </button>

            <button
              onClick={() => handleAction(() => api.simSpawnWave())}
              className="inline-flex items-center gap-1 rounded-lg bg-slate-800 px-2 py-1 font-semibold text-emerald-300 hover:bg-slate-700 cursor-pointer"
              title="Spawn a 3-student multi-restaurant order wave now"
            >
              <Plus className="h-3 w-3" /> Wave
            </button>

            <button
              onClick={() => handleAction(() => api.simKitchenDelay())}
              className="inline-flex items-center gap-1 rounded-lg bg-slate-800 px-2 py-1 font-semibold text-amber-300 hover:bg-slate-700 cursor-pointer"
              title="Inject +16 min kitchen delay to test VRPTW re-routing"
            >
              <AlertTriangle className="h-3 w-3" /> Delay
            </button>

            <button
              onClick={() => handleAction(() => api.simReset())}
              className="inline-flex items-center gap-1 rounded-lg bg-slate-800 px-2 py-1 font-semibold text-slate-300 hover:bg-slate-700 cursor-pointer"
              title="Reset simulation back to 8:00 PM"
            >
              <RotateCcw className="h-3 w-3" />
            </button>
          </div>
        </div>
      </div>

      <main className="flex-1">{children}</main>

      <footer className="border-t border-slate-200 bg-white px-4 py-3 text-center text-[11px] text-slate-500">
        Gate Windows Prototype (Swiggy Food for Thought 2.0) • Real Swiggy Food MCP (`mcp.swiggy.com/food`) isolated from simulated multi-user campus dispatch &amp; telemetry.
      </footer>
    </div>
  );
}
