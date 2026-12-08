import React from 'react';

const TONES = {
  neutral: 'bg-slate-100 text-slate-700',
  orange: 'bg-orange-100 text-orange-800',
  green: 'bg-emerald-100 text-emerald-800',
  amber: 'bg-amber-100 text-amber-900',
  rose: 'bg-rose-100 text-rose-800',
  dark: 'bg-slate-900 text-white',
};

export function Badge({ tone = 'neutral', children, title }) {
  return (
    <span title={title} className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${TONES[tone]}`}>
      {children}
    </span>
  );
}

export function SourceBadge({ source }) {
  return source === 'SWIGGY_MCP_LIVE' ? (
    <Badge tone="green" title="Restaurants, menus and prices come from Swiggy Food MCP">Live Swiggy MCP</Badge>
  ) : (
    <Badge tone="amber" title="Made-up restaurants, menus and prices for the demo">Sample data</Badge>
  );
}

export function SimulatedNote({ children }) {
  return <p className="text-[11px] text-slate-500">Simulated, needs Swiggy dispatch. {children}</p>;
}

const BUTTONS = {
  primary: 'bg-[#FC8019] text-white hover:bg-orange-600',
  dark: 'bg-slate-900 text-white hover:bg-slate-700',
  ghost: 'border border-slate-300 bg-white text-slate-800 hover:bg-slate-50',
};

export function Button({ variant = 'ghost', small = false, className = '', ...props }) {
  return (
    <button
      type="button"
      className={`inline-flex items-center justify-center gap-1.5 rounded-xl font-semibold transition cursor-pointer disabled:cursor-not-allowed disabled:opacity-40 ${
        small ? 'px-2.5 py-1 text-xs' : 'px-4 py-2.5 text-sm'
      } ${BUTTONS[variant]} ${className}`}
      {...props}
    />
  );
}

export function Card({ title, aside, children, className = '' }) {
  return (
    <section className={`rounded-2xl border border-slate-200 bg-white p-5 space-y-4 ${className}`}>
      {title && (
        <header className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="font-display text-base font-bold text-slate-900">{title}</h2>
          {aside}
        </header>
      )}
      {children}
    </section>
  );
}

export const rupees = (v) => {
  const n = Number(v || 0);
  return `${n < 0 ? '−' : ''}₹${Math.abs(n).toLocaleString('en-IN', { maximumFractionDigits: 2 })}`;
};
