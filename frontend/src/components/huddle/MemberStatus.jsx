import React, { useEffect, useState } from 'react';
import { Clock } from 'lucide-react';
import { api } from '../../services/api';
import { Badge, Button, Card, rupees } from './ui';

const FLOW = ['RESERVED', 'CONFIRMED', 'PAID', 'PREPARING', 'ON_THE_WAY', 'ARRIVED', 'COLLECTED'];
const FLOW_LABEL = {
  RESERVED: 'Reserved',
  CONFIRMED: 'Confirmed',
  PAID: 'Paid',
  PREPARING: 'Preparing',
  ON_THE_WAY: 'On the way',
  ARRIVED: 'Arrived',
  COLLECTED: 'Collected',
};
const BRANCH_TONE = {
  DROPPED_UNPAID: 'rose',
  FALLBACK_CHOICE: 'amber',
  NORMAL_DELIVERY: 'neutral',
  CANCELLED_FREE: 'neutral',
  REFUNDED: 'amber',
};

/** Reserved → Confirmed → Paid → Preparing → On the way → Arrived, as dots. */
export function StatusTrail({ status }) {
  const at = FLOW.indexOf(status);
  if (at < 0) return null;
  return (
    <ol className="flex flex-wrap items-center gap-1 text-[10px]" aria-label="Order status">
      {FLOW.map((s, i) => (
        <li
          key={s}
          aria-current={i === at ? 'step' : undefined}
          className={`rounded-full px-1.5 py-0.5 ${
            i < at ? 'bg-emerald-100 text-emerald-800' : i === at ? 'bg-[#FC8019] font-bold text-white' : 'bg-slate-100 text-slate-400'
          }`}
        >
          {FLOW_LABEL[s]}
        </li>
      ))}
    </ol>
  );
}

/** The window's own clock, with buttons to move it (demo only). */
export function ClockBar({ entry, run, busy }) {
  const { pool, times } = entry;
  const movable = ['OPEN', 'CUTOFF', 'OPTIMISED'].includes(pool.status);
  if (!movable) return null;
  return (
    <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-900 px-3 py-2 text-xs text-white">
      <span className="inline-flex items-center gap-1.5">
        <Clock className="h-3.5 w-3.5 text-orange-300" />
        Now <strong>{times.now}</strong>
        {times.nextEvent && <span className="text-slate-300"> · next: {times.nextEvent}</span>}
      </span>
      <span className="flex flex-wrap gap-1.5">
        <Button small disabled={busy} onClick={() => run(() => api.huddleClock(pool.id, 5))}>
          +5 min
        </Button>
        <Button small disabled={busy || !times.nextEvent} onClick={() => run(() => api.huddleNextEvent(pool.id))}>
          Skip to {times.nextEvent || 'next'}
        </Button>
      </span>
    </div>
  );
}

function SwapPicker({ entry, line, run, busy }) {
  const [items, setItems] = useState([]);
  const [pick, setPick] = useState('');
  useEffect(() => {
    api
      .huddleMenu(entry.pool.id, line.restaurantId)
      .then((menu) => setItems(menu.filter((i) => i.id !== line.menuItemId)))
      .catch(() => setItems([]));
  }, [entry.pool.id, line.restaurantId, line.menuItemId]);
  return (
    <span className="flex flex-wrap items-center gap-1.5">
      <select
        value={pick}
        onChange={(e) => setPick(e.target.value)}
        className="rounded-lg border border-slate-300 bg-white px-2 py-1 text-xs"
        aria-label={`Swap ${line.itemName} for`}
      >
        <option value="">Swap for…</option>
        {items.map((i) => (
          <option key={i.id} value={i.id}>
            {i.name} ({rupees(i.priceInr)})
          </option>
        ))}
      </select>
      <Button small disabled={busy || !pick} onClick={() => run(() => api.huddleResolveLine(entry.pool.id, line.id, 'SWAP', pick))}>
        Swap
      </Button>
      <Button small disabled={busy} onClick={() => run(() => api.huddleResolveLine(entry.pool.id, line.id, 'REFUND'))}>
        Refund
      </Button>
    </span>
  );
}

/** Every real member's status, with the branches they can act on. */
export function MemberStatusCard({ entry, persona, run, busy }) {
  const { pool, memberStates = [], lines } = entry;
  if (memberStates.length === 0) return null;
  const unavailable = lines.filter((l) => l.unavailable);
  const locked = (entry.restaurants || []).filter((r) => r.state !== 'OPEN' && r.members > 0);
  const canReport = ['OPEN', 'CUTOFF', 'OPTIMISED', 'ORDERED'].includes(pool.status) && locked.length > 0;
  return (
    <Card title="Who's in, and where their order is">
      <ul className="space-y-2">
        {memberStates.map((m) => {
          const mine = m.memberId === persona?.id;
          return (
            <li key={m.memberId} className={`space-y-1.5 rounded-xl border p-2.5 text-xs ${mine ? 'border-[#FC8019]' : 'border-slate-200'}`}>
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="text-sm font-bold text-slate-900">
                  {m.memberName}
                  {mine && <span className="ml-1 text-[11px] font-medium text-[#FC8019]">(you)</span>}
                </span>
                <span className="flex flex-wrap items-center gap-1.5">
                  {m.feeInr != null && (
                    <span className="text-slate-600">
                      delivery {rupees(m.feeInr)}
                      {m.confirmedFeeInr != null ? ' final' : m.lockedFeeInr != null ? ' · locked, can only drop' : ''}
                    </span>
                  )}
                  {BRANCH_TONE[m.status] && <Badge tone={BRANCH_TONE[m.status]}>{m.label}</Badge>}
                </span>
              </div>
              <StatusTrail status={m.status} />
              {m.status === 'CONFIRMED' && m.payBy && (
                <p className="text-amber-900">Pay by {m.payBy}, or you are dropped before the order is sent (nothing is charged).</p>
              )}
              {m.note && <p className="text-slate-500">{m.note}</p>}
              {m.refundedInr > 0 && <p className="text-emerald-700">Refunded {rupees(m.refundedInr)}.</p>}
              {m.status === 'FALLBACK_CHOICE' && (
                <div className="flex flex-wrap gap-2">
                  <Button small variant="primary" disabled={busy} onClick={() => run(() => api.huddleFallbackChoice(pool.id, m.memberId, 'NORMAL'))}>
                    Switch to normal delivery at {rupees(m.normalDeliveryInr)}
                  </Button>
                  <Button small disabled={busy} onClick={() => run(() => api.huddleFallbackChoice(pool.id, m.memberId, 'CANCEL'))}>
                    Cancel free
                  </Button>
                </div>
              )}
              {unavailable
                .filter((l) => l.memberId === m.memberId)
                .map((l) => (
                  <div key={l.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-amber-50 px-2 py-1.5 text-amber-950">
                    <span>
                      <strong>{l.itemName}</strong> is no longer available.
                    </span>
                    <SwapPicker entry={entry} line={l} run={run} busy={busy} />
                  </div>
                ))}
            </li>
          );
        })}
      </ul>
      {canReport && (
        <div className="flex flex-wrap items-center gap-2 border-t border-slate-100 pt-2 text-[11px] text-slate-500">
          Simulate a problem after cutoff:
          {locked.slice(0, 2).map((r) => {
            const line = lines.find((l) => l.restaurantId === r.id && !l.unavailable);
            return line ? (
              <Button
                key={r.id}
                small
                disabled={busy}
                onClick={() => run(() => api.huddleUnavailable(pool.id, { menuItemId: line.menuItemId }))}
              >
                {line.itemName} sold out
              </Button>
            ) : null;
          })}
        </div>
      )}
    </Card>
  );
}
