import React from 'react';
import { NavLink, Link } from 'react-router-dom';
import { Compass, MessageSquare, Smartphone, Truck, BarChart3, Plug, Bell, ShieldCheck } from 'lucide-react';
import { useApp } from '../context/AppContext';

export default function Navbar() {
  const { mcpStatus, notifications, cart } = useApp();
  const itemCount = cart.items.reduce((sum, i) => sum + i.quantity, 0);

  const navItemClass = ({ isActive }) =>
    `flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-sm font-semibold transition-all ${
      isActive
        ? 'bg-[#FC8019] text-white shadow-sm'
        : 'text-slate-600 hover:text-slate-900 hover:bg-slate-100'
    }`;

  return (
    <header className="sticky top-0 z-40 border-b border-slate-200 bg-white/95 backdrop-blur">
      <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3 px-4 py-2.5">
        <Link to="/" className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-[#FC8019] to-orange-600 text-white font-extrabold shadow-sm">
            HW
          </div>
          <div>
            <div className="flex items-center gap-2">
              <span className="font-display text-base font-extrabold tracking-tight text-slate-900">
                Swiggy Huddle Windows
              </span>
              <span className="hidden sm:inline-block rounded-full bg-orange-50 px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider text-orange-700 border border-orange-200">
                Prototype
              </span>
            </div>
            <p className="text-[11px] text-slate-500">Shared Hostel Delivery Windows • Food for Thought 2.0</p>
          </div>
        </Link>

        <nav className="flex flex-wrap items-center gap-1">
          <NavLink to="/" end className={navItemClass}>
            <Compass className="h-4 w-4" />
            <span>Demo Story</span>
          </NavLink>
          <NavLink to="/chat" className={navItemClass}>
            <MessageSquare className="h-4 w-4" />
            <span>Group Chat</span>
          </NavLink>
          <NavLink to="/student" className={navItemClass}>
            <Smartphone className="h-4 w-4" />
            <span>Student Web</span>
            {itemCount > 0 && (
              <span className="ml-0.5 rounded-full bg-slate-900 px-1.5 py-0.2 text-[10px] text-white">
                {itemCount}
              </span>
            )}
          </NavLink>
          <NavLink to="/ops" className={navItemClass}>
            <Truck className="h-4 w-4" />
            <span>Ops &amp; Map</span>
          </NavLink>
          <NavLink to="/business" className={navItemClass}>
            <BarChart3 className="h-4 w-4" />
            <span>Economics</span>
          </NavLink>
          <NavLink to="/mcp" className={navItemClass}>
            <Plug className="h-4 w-4" />
            <span>Swiggy MCP</span>
          </NavLink>
        </nav>

        <div className="flex items-center gap-2">
          <Link
            to="/mcp"
            className={`flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold border transition ${
              mcpStatus.connected
                ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                : 'bg-amber-50 text-amber-800 border-amber-200'
            }`}
            title="Whether a Swiggy account is connected. Each screen labels its own data."
          >
            <ShieldCheck className="h-3.5 w-3.5" />
            <span className="hidden md:inline">{mcpStatus.connected ? 'Swiggy connected' : 'Swiggy not connected'}</span>
          </Link>

          <Link
            to="/student/orders"
            className="relative flex items-center justify-center rounded-lg border border-slate-200 p-1.5 text-slate-600 hover:bg-slate-100"
            title="Student Notifications & Orders"
          >
            <Bell className="h-4 w-4" />
            {notifications.length > 0 && (
              <span className="absolute -right-1 -top-1 flex h-4 w-4 items-center justify-center rounded-full bg-[#FC8019] text-[10px] font-bold text-white">
                {Math.min(notifications.length, 9)}
              </span>
            )}
          </Link>
        </div>
      </div>
    </header>
  );
}
