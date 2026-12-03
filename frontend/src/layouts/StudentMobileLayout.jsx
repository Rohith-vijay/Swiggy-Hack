import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Bell, ChevronRight, MapPin, Sparkles, Users } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { api } from '../services/api';

export default function StudentMobileLayout({ title, subtitle, backTo, children }) {
  const { students, activeStudent, setActiveStudent, mcpStatus, cart, notifications, simState } = useApp();
  const [peerWindows, setPeerWindows] = useState([]);
  const count = cart.items.reduce((s, i) => s + i.quantity, 0);
  const total = cart.items.reduce((s, i) => s + i.unitPriceInr * i.quantity, 0);

  useEffect(() => {
    api.getWindows(cart.gateId, cart.restaurant?.id || '').then(setPeerWindows).catch(() => {});
  }, [cart.gateId, cart.restaurant?.id, simState.simMinute]);

  const studentNotifs = notifications.filter((n) => n.studentId === activeStudent.id);
  const latestAlert = studentNotifs[0];
  const activeSlot = peerWindows.find((w) => w.id === cart.windowId);

  return (
    <div className="mx-auto max-w-6xl px-4 py-6">
      <div className="grid gap-6 lg:grid-cols-[410px_1fr] items-start">
        {/* Mobile Device Frame */}
        <div className="mx-auto w-full max-w-[410px] overflow-hidden rounded-[2.2rem] border-4 border-slate-900 bg-slate-50 shadow-2xl">
          <div className="bg-white border-b border-slate-200 px-4 pt-3 pb-3 space-y-2">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                {backTo && (
                  <Link to={backTo} className="rounded-lg p-1 text-slate-600 hover:bg-slate-100">
                    <ArrowLeft className="h-4 w-4" />
                  </Link>
                )}
                <div>
                  <h1 className="font-display text-sm font-extrabold text-slate-900">{title}</h1>
                  {subtitle && <p className="text-[11px] text-slate-500">{subtitle}</p>}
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
            <div className="flex items-center justify-between text-[11px]">
              <span className="inline-flex items-center gap-1 font-medium text-slate-600">
                <MapPin className="h-3 w-3 text-[#FC8019]" />
                {activeStudent.hostelBlock || 'KL University'} • {simState.simTimeStr}
              </span>
              <span className={`rounded-full px-2 py-0.5 font-semibold ${mcpStatus.connected ? 'bg-emerald-100 text-emerald-800' : 'bg-amber-100 text-amber-800'}`}>
                {mcpStatus.connected ? 'Live MCP' : 'Demo Mode'}
              </span>
            </div>
          </div>

          <div className="min-h-[550px] max-h-[650px] overflow-y-auto p-4 space-y-4">
            {children}
          </div>

          {count > 0 && (
            <div className="border-t border-slate-200 bg-white p-3">
              <Link
                to="/student/cart"
                className="flex items-center justify-between rounded-xl bg-[#FC8019] px-4 py-2.5 text-white shadow-md hover:bg-orange-600 transition"
              >
                <div className="text-xs">
                  <span className="font-bold">{count} item{count > 1 ? 's' : ''}</span> • ₹{total.toFixed(0)}
                  <div className="text-[10px] text-orange-100">{cart.restaurant?.name}</div>
                </div>
                <span className="flex items-center gap-1 text-xs font-bold">
                  View Cart <ChevronRight className="h-4 w-4" />
                </span>
              </Link>
            </div>
          )}
        </div>

        {/* Desktop Live Companion Context */}
        <div className="hidden lg:flex flex-col gap-4">
          {/* Live Push Alert Card */}
          {latestAlert && (
            <div className="rounded-2xl border-2 border-emerald-300 bg-emerald-50 p-4 shadow-xs flex items-start gap-3">
              <div className="rounded-xl bg-emerald-600 p-2 text-white shrink-0">
                <Bell className="h-4 w-4" />
              </div>
              <div className="text-xs space-y-0.5">
                <div className="font-extrabold text-emerald-950">
                  Live Alert for {activeStudent.name}: {latestAlert.title}
                </div>
                <p className="text-emerald-900">{latestAlert.message}</p>
              </div>
            </div>
          )}

          {/* Live Peer Compatibility Signal */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-base font-bold text-slate-900 flex items-center gap-2">
                <Users className="h-4 w-4 text-[#FC8019]" />
                Live Gate &amp; Slot Liquidity ({simState.simTimeStr})
              </h2>
              <span className="rounded-full bg-orange-50 px-2.5 py-0.5 text-[11px] font-bold text-[#FC8019]">
                {cart.gateId.replace('GATE-KL-', '')} Gate
              </span>
            </div>
            <p className="text-xs text-slate-600">
              As students across KL University place independent orders in the continuous demo, slot compatibility updates in real time:
            </p>
            <div className="grid grid-cols-2 gap-2.5 text-xs">
              {peerWindows.slice(1, 5).map((w) => (
                <div key={w.id} className={`rounded-xl border p-2.5 ${w.id === cart.windowId ? 'border-emerald-400 bg-emerald-50/60' : 'border-slate-200 bg-slate-50'}`}>
                  <div className="font-bold text-slate-900">{w.label}</div>
                  <div className="text-[11px] text-slate-600 mt-0.5">
                    {w.compatibleActiveOrders} orders queued • {w.compatibleActiveOrders > 0 ? 'High batch match (-₹4)' : 'Open slot'}
                  </div>
                </div>
              ))}
            </div>
            {activeSlot && (
              <div className="rounded-xl bg-slate-900 px-3.5 py-2.5 text-xs text-slate-200">
                Current Selection: <strong>{activeSlot.label}</strong> ({activeSlot.compatibleActiveOrders} active orders at this gate).
              </div>
            )}
          </div>

          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-3">
            <h3 className="font-display text-sm font-bold text-slate-900">Quick Student Flow Links</h3>
            <div className="grid grid-cols-3 gap-2 text-xs">
              <Link to="/student" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">1. Home</Link>
              <Link to="/student/restaurants" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">2. Restaurants</Link>
              <Link to="/student/delivery-mode" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">3. Mode</Link>
              <Link to="/student/gate" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">4. Gate</Link>
              <Link to="/student/window" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">5. Window</Link>
              <Link to="/student/orders" className="rounded-xl border border-slate-200 p-2.5 hover:border-[#FC8019] font-semibold">6. Track</Link>
            </div>
            <div className="rounded-xl border border-orange-200 bg-orange-50/70 p-3 text-[11px] text-orange-950 flex items-start gap-2">
              <Sparkles className="h-4 w-4 text-[#FC8019] shrink-0 mt-0.5" />
              <span>
                Switch between all 16 seeded students (e.g., Rohith, Ananya, Karthik, Niharika) to inspect independent orders, T-7m walk-to-gate alerts, and gate deliveries across all 4 gates.
              </span>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
