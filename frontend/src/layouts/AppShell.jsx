import React, { useState } from 'react';
import { useLocation } from 'react-router-dom';
import { Play, Pause, FastForward, RotateCcw, Clock, Activity, ChevronDown, ChevronUp } from 'lucide-react';
import Navbar from '../components/Navbar';
import { useApp } from '../context/AppContext';
import { api } from '../services/api';

export default function AppShell({ children }) {
  const { simState, setSimState, triggerRefresh } = useApp();
  const [showSimBar, setShowSimBar] = useState(false);
  // The campus clock drives the student and ops screens only.
  const { pathname } = useLocation();
  const usesClock = pathname.startsWith('/student') || pathname.startsWith('/ops');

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

      {/* Clean Compact Telemetry Strip (Full Controls Expand on Demand) */}
      {usesClock && (
      <div className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-7xl items-center justify-between px-4 py-1 text-[11px] text-slate-600">
          <div className="flex items-center gap-2 min-w-0">
            <span className={`inline-block h-2 w-2 rounded-full ${simState.running ? 'bg-emerald-500' : 'bg-slate-400'}`} />
            <span className="font-semibold">
              {simState.running ? `Live Sim Running (${simState.simTimeStr})` : `Guided Demo Paused (${simState.simTimeStr})`}
            </span>
            <span className="hidden md:inline text-slate-400 truncate max-w-md">• {simState.lastEventMessage}</span>
          </div>
          <button
            onClick={() => setShowSimBar((v) => !v)}
            className="inline-flex items-center gap-1 font-bold text-slate-700 hover:text-[#FC8019] cursor-pointer"
          >
            <span>{showSimBar ? 'Hide Sim Controls' : 'Sim Clock Controls'}</span>
            {showSimBar ? <ChevronUp className="h-3 w-3" /> : <ChevronDown className="h-3 w-3" />}
          </button>
        </div>
      </div>
      )}

      {usesClock && showSimBar && (
        <div className="border-b border-slate-800 bg-slate-900 text-white">
          <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-2 px-4 py-1.5 text-xs">
            <div className="flex items-center gap-3 min-w-0">
              <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 font-bold ${
                simState.running ? 'bg-emerald-500/20 text-emerald-300 border border-emerald-500/40' : 'bg-slate-700 text-slate-300'
              }`}>
                <Clock className="h-3 w-3" /> {simState.simTimeStr}
              </span>
              <span className="hidden md:inline-flex items-center gap-1.5 text-slate-300 truncate max-w-md">
                <Activity className="h-3.5 w-3.5 text-[#FC8019] shrink-0" />
                <span className="truncate">{simState.lastEventMessage}</span>
              </span>
            </div>

            <div className="flex flex-wrap items-center gap-1.5">
              <button
                onClick={handleToggle}
                className={`inline-flex items-center gap-1 rounded-lg px-2.5 py-1 font-bold transition cursor-pointer ${
                  simState.running ? 'bg-amber-500 text-slate-950 hover:bg-amber-400' : 'bg-emerald-500 text-slate-950 hover:bg-emerald-400'
                }`}
              >
                {simState.running ? <Pause className="h-3 w-3" /> : <Play className="h-3 w-3" />}
                <span>{simState.running ? 'Pause Clock' : 'Resume Clock'}</span>
              </button>
              {[1, 2, 5].map((spd) => (
                <button
                  key={spd}
                  onClick={() => handleSpeed(spd)}
                  className={`rounded-md px-1.5 py-0.5 text-[11px] font-bold cursor-pointer ${
                    simState.speed === spd ? 'bg-[#FC8019] text-white' : 'text-slate-400 hover:text-white'
                  }`}
                >
                  {spd}x
                </button>
              ))}
              <button
                onClick={() => handleAction(() => api.simTick(2))}
                className="inline-flex items-center gap-1 rounded-lg bg-slate-800 px-2 py-1 font-semibold text-slate-200 hover:bg-slate-700 cursor-pointer"
              >
                <FastForward className="h-3 w-3" /> +2m
              </button>
              <button
                onClick={() => handleAction(() => api.simReset())}
                className="inline-flex items-center gap-1 rounded-lg bg-slate-800 px-2 py-1 font-semibold text-slate-300 hover:bg-slate-700 cursor-pointer"
              >
                <RotateCcw className="h-3 w-3" /> Reset Clock
              </button>
            </div>
          </div>
        </div>
      )}

      <main className="flex-1">{children}</main>

      <footer className="border-t border-slate-200 bg-white px-4 py-3 text-center text-[11px] text-slate-500">
        Huddle Windows is a student team prototype for Swiggy Food for Thought 2.0, not a Swiggy product. Pooling and dispatch are simulated; no orders are placed.
      </footer>
    </div>
  );
}
