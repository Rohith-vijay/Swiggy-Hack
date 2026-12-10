import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Bell, ChevronRight, MapPin, ShieldCheck, Sparkles, Clock } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { api } from '../services/api';

export default function StudentMobileLayout({ title, subtitle, backTo, children, hideCartBar = false }) {
  const { students, activeStudent, setActiveStudent, mcpStatus, cart, notifications, simState } = useApp();
  const [peerWindows, setPeerWindows] = useState([]);
  const count = cart.items.reduce((s, i) => s + i.quantity, 0) + (cart.secondItems || []).reduce((s, i) => s + i.quantity, 0);
  const total =
    cart.items.reduce((s, i) => s + i.unitPriceInr * i.quantity, 0) +
    (cart.secondItems || []).reduce((s, i) => s + i.unitPriceInr * i.quantity, 0);

  const studentNotifs = notifications.filter((n) => n.studentId === activeStudent.id);

  useEffect(() => {
    api.getWindows(cart.gateId || 'GATE-KL-MAIN', cart.restaurant?.id || '').then(setPeerWindows).catch(() => {});
  }, [cart.gateId, cart.restaurant?.id, simState.ticks]);

  return (
    <div className="mx-auto max-w-6xl px-4 py-6">
      <p className="mb-4 rounded-xl border border-amber-200 bg-amber-50 px-4 py-2.5 text-xs text-amber-950">
        <strong>Our earlier Gate Windows layer:</strong> each student orders alone and picks a 15-minute gate window. Its fees
        belong to that model. Current pooled pricing is in <Link to="/chat" className="font-semibold underline">Group Chat</Link>.
      </p>
      <div className="grid gap-6 lg:grid-cols-[410px_1fr] items-start">
        {/* Mobile Device Frame */}
        <div className="mx-auto w-full max-w-[410px] overflow-hidden rounded-[2rem] border-4 border-slate-900 bg-slate-50 shadow-2xl">
          <div className="bg-white border-b border-slate-200 px-4 pt-3 pb-3 space-y-2">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2 min-w-0">
                {backTo && (
                  <Link
                    to={backTo}
                    aria-label="Go back"
                    className="rounded-lg p-1 text-slate-600 hover:bg-slate-100 shrink-0"
                  >
                    <ArrowLeft className="h-4 w-4" />
                  </Link>
                )}
                <div className="min-w-0">
                  <h1 className="font-display text-sm font-extrabold text-slate-900 truncate">{title}</h1>
                  {subtitle && <p className="text-[11px] text-slate-500 truncate">{subtitle}</p>}
                </div>
              </div>
              <select
                id="active-student-select"
                name="activeStudentId"
                aria-label="Active Student Persona"
                value={activeStudent.id}
                onChange={(e) => {
                  const found = students.find((s) => s.id === e.target.value);
                  if (found) setActiveStudent(found);
                }}
                className="rounded-lg border border-slate-200 bg-slate-50 px-2 py-1 text-xs font-semibold text-slate-800"
              >
                {students.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name}
                  </option>
                ))}
              </select>
            </div>
            <div className="flex items-center justify-between gap-2 text-[11px]">
              <span className="inline-flex items-center gap-1 font-medium text-slate-600 min-w-0">
                <MapPin className="h-3 w-3 text-[#FC8019] shrink-0" />
                <span className="truncate">Gate-Permitted Campus Model • {activeStudent.hostelBlock || 'Hostel'}</span>
              </span>
              <span
                className={`rounded-full px-2 py-0.5 font-semibold shrink-0 ${
                  mcpStatus.connected ? 'bg-emerald-100 text-emerald-800' : 'bg-amber-100 text-amber-800'
                }`}
              >
                {mcpStatus.connected ? 'Live MCP' : 'Demo Mode'}
              </span>
            </div>
          </div>

          <div className="min-h-[550px] max-h-[650px] overflow-y-auto p-4 space-y-4">
            {children}
          </div>

          {count > 0 && !hideCartBar && (
            <div className="border-t border-slate-200 bg-white p-3">
              <Link
                to="/student/cart"
                className="flex items-center justify-between rounded-xl bg-[#FC8019] px-4 py-2.5 text-white shadow-md hover:bg-orange-600 transition"
              >
                <div className="text-xs">
                  <span className="font-bold">
                    {count} item{count > 1 ? 's' : ''}
                  </span>{' '}
                  • ₹{total.toFixed(0)}
                  <div className="text-[10px] text-orange-100">
                    {cart.restaurant?.name}
                    {cart.secondRestaurant ? ` + ${cart.secondRestaurant.name} (same delivery)` : ''}
                  </div>
                </div>
                <span className="flex items-center gap-1 text-xs font-bold">
                  View Cart <ChevronRight className="h-4 w-4" />
                </span>
              </Link>
            </div>
          )}
        </div>

        {/* Live Desktop Companion Panel */}
        <div className="hidden lg:flex flex-col gap-4">
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-base font-bold text-slate-900">
                Customer-Controlled Window Layer — {activeStudent.name}
              </h2>
              <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2.5 py-0.5 font-mono text-xs font-bold text-slate-700">
                <Clock className="h-3 w-3 text-[#FC8019]" />
                {simState.simTimeStr}
              </span>
            </div>
            <p className="text-xs text-slate-600 leading-relaxed">
              Students place <strong>independent orders from any restaurant</strong> without organizing a group cart.
              Selecting a 15-minute window gives Swiggy&apos;s batching engine an explicit coordination signal while protecting
              curfew promises and food freshness (`≤ 20m` bag dwell).
            </p>
            <div className="grid grid-cols-2 sm:grid-cols-3 gap-2 text-xs">
              <Link to="/student" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">1. Student Home</Link>
              <Link to="/student/restaurants" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">2. Discover Food</Link>
              <Link to="/student/delivery-mode" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">3. Flexible Window</Link>
              <Link to="/student/gate" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">4. Select Gate</Link>
              <Link to="/student/window" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">5. Pick 15m Slot</Link>
              <Link to="/student/orders" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">6. Track & Modify</Link>
            </div>
          </div>

          {studentNotifs.length > 0 && (
            <div className="rounded-2xl border border-emerald-200 bg-emerald-50/80 p-4 space-y-1.5">
              <div className="flex items-center gap-2 text-xs font-bold text-emerald-900">
                <Bell className="h-4 w-4 text-emerald-700" />
                <span>Latest Alert for {activeStudent.name}: {studentNotifs[0].title}</span>
              </div>
              <p className="text-xs text-emerald-800">{studentNotifs[0].message}</p>
            </div>
          )}

          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-3">
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                <Sparkles className="h-3.5 w-3.5 text-[#FC8019]" /> Live Window Demand & Confidence ({cart.gateId})
              </span>
              <Link to="/ops" className="text-xs font-bold text-[#FC8019] hover:underline">
                Open Ops Map →
              </Link>
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
              {peerWindows.map((w) => (
                <div
                  key={w.id}
                  className={`rounded-xl border p-2.5 text-xs ${
                    w.feasibleForSelection ? 'border-slate-200 bg-slate-50' : 'border-slate-100 bg-slate-100/60 opacity-60'
                  }`}
                >
                  <div className="font-bold text-slate-800">{w.label}</div>
                  <div className="text-[11px] text-slate-600 mt-0.5">
                    {w.compatibleActiveOrders} order{w.compatibleActiveOrders === 1 ? '' : 's'} • {w.demandLevel || 'OPEN'}
                  </div>
                  <div className="text-[10px] font-semibold mt-0.5 text-emerald-700">
                    {w.feasibleForSelection
                      ? w.coordinationEligible
                        ? 'Coordination likely'
                        : `${w.confidence || 'HIGH'} confidence`
                      : 'Closed for prep'}
                  </div>
                </div>
              ))}
            </div>
          </div>

          <div className="rounded-2xl border border-slate-200 bg-slate-900 p-4 text-xs text-slate-200 flex items-start gap-2.5">
            <ShieldCheck className="h-4 w-4 text-emerald-400 shrink-0 mt-0.5" />
            <div>
              <strong>Real vs. Simulated Campus Scope:</strong> KL University prohibits outside deliveries; this simulation models
              verified gate-delivery campus corridors (e.g., VIT-AP / SRM-AP pattern) and gated residential perimeters.
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
