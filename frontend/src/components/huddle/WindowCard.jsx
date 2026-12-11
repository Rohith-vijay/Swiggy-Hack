import React, { useEffect, useState } from 'react';
import { Plus, Trash2, Users } from 'lucide-react';
import { api } from '../../services/api';
import { Badge, Button, Card, SourceBadge, rupees } from './ui';
import { ClockBar } from './MemberStatus';

const STATUS_TONE = {
  OPEN: 'green',
  CUTOFF: 'amber',
  OPTIMISED: 'orange',
  ORDERED: 'dark',
  DISPATCHED: 'dark',
  DELIVERED: 'green',
  CREDITED: 'rose',
  MISSED: 'rose',
  FALLBACK: 'amber',
};

export function Comparison({ saves, solo }) {
  if (saves === null || saves === undefined) {
    return <span className="text-slate-500">Get the real Swiggy price to compare with ordering alone.</span>;
  }
  if (saves < 0) {
    return <span className="font-semibold text-amber-800">Joining doesn’t save you money right now.</span>;
  }
  if (saves === 0) return <span className="text-slate-600">Same price as ordering alone.</span>;
  return (
    <span className="font-semibold text-emerald-700">
      You save {rupees(saves)} against {rupees(solo)} alone.
    </span>
  );
}

function FeeMeter({ entry, persona }) {
  const { feeLadder, effectiveMembers, simulatedMembers, pool, members, joinFeeInr, pending } = entry;
  const short = Math.max(0, pool.minPoolSize - effectiveMembers);
  const mine = members.find((m) => m.memberId === persona.id);
  const finalFee = (entry.memberStates || []).find((m) => m.memberId === persona.id)?.confirmedFeeInr ?? null;
  const waiting = pending.filter((p) => p.memberId === persona.id);
  const sample = pool.dataSource !== 'SWIGGY_MCP_LIVE';
  // Not in the window yet: compare the joining fee with the sample solo fee. Live prices need a real cart.
  const joinSaves = sample ? feeLadder.soloDeliveryFeeInr - joinFeeInr : null;

  return (
    <div className="space-y-3 rounded-xl border border-orange-200 bg-orange-50/60 p-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div className="min-w-0 flex-1 basis-56">
          <div className="text-xs font-semibold text-slate-600">
            {mine
              ? `${persona.name}’s delivery fee`
              : waiting.length > 0
                ? `If ${persona.name} orders from the main restaurant instead`
                : `Delivery fee if ${persona.name} joins now`}
          </div>
          <div className="font-display text-3xl font-extrabold text-[#FC8019]">{rupees(mine ? mine.feeInr : joinFeeInr)}</div>
          {mine && finalFee != null && (
            <div className="text-[11px] font-semibold text-emerald-800">Final: set when your restaurant closed.</div>
          )}
          {mine && finalFee == null && mine.lockedFeeInr != null && (
            <div className="text-[11px] font-semibold text-emerald-800">
              Locked at {rupees(mine.lockedFeeInr)} when you joined. It can only go down; extra rider runs are on Swiggy.
            </div>
          )}
          <div className="text-xs">
            {mine ? (
              <Comparison saves={mine.savesInr} solo={mine.soloPriceInr} />
            ) : (
              <Comparison saves={joinSaves} solo={feeLadder.soloDeliveryFeeInr + feeLadder.platformFeeInr} />
            )}
          </div>
          <div className="text-[11px] text-slate-500">
            Plus the {rupees(feeLadder.platformFeeInr)} platform fee per order, paid alone or pooled.
            {sample && ' Solo price is illustrative.'}
          </div>
        </div>
        <div className="text-right text-xs text-slate-600">
          <div className="flex items-center justify-end gap-1 text-sm font-bold text-slate-900">
            <Users className="h-4 w-4" /> {effectiveMembers} joined
          </div>
          {simulatedMembers > 0 && <div>{simulatedMembers} of them simulated</div>}
          <div>{short > 0 ? `${short} more needed by cutoff` : 'Pool is on · no size cap'}</div>
        </div>
      </div>
      {waiting.map((p) => (
        <p key={p.restaurantId} className="rounded-lg bg-amber-100 px-3 py-2 text-xs text-amber-950">
          Your {(entry.restaurants || []).find((r) => r.id === p.restaurantId)?.name || 'extra-restaurant'} order is waiting for 1 more person. When it unlocks you pay at most{' '}
          <strong>{rupees(p.extraDeliveryInr)}</strong> {mine ? 'more ' : ''}delivery and <strong>{rupees(p.platformFeeInr)}</strong> platform fee.
          Nobody else’s fee changes.
        </p>
      ))}
      <div>
        <div className="mb-1 text-[11px] text-slate-500">More people, cheaper: if everyone orders from one restaurant</div>
        <div className="grid grid-cols-5 gap-1.5 text-center text-[11px]">
          {feeLadder.steps.map((s) => (
            <div
              key={s.members}
              className={`rounded-lg border bg-white p-1.5 ${s.reached ? 'border-[#FC8019] text-slate-900' : 'border-slate-200 text-slate-500'}`}
            >
              <div>{s.members}+</div>
              <div className="font-bold">{rupees(s.feePerMemberInr)}</div>
            </div>
          ))}
        </div>
      </div>
      <p className="text-[11px] text-slate-500">
        {feeLadder.label}: {feeLadder.formula}
      </p>
    </div>
  );
}

function MenuPicker({ entry, persona, run, busy }) {
  const { pool, curatedRestaurants } = entry;
  const [restaurantId, setRestaurantId] = useState(pool.primaryRestaurantId);
  const [items, setItems] = useState([]);
  const [problem, setProblem] = useState('');

  useEffect(() => setRestaurantId(pool.primaryRestaurantId), [pool.id, pool.primaryRestaurantId]);

  useEffect(() => {
    let cancelled = false;
    setProblem('');
    api
      .huddleMenu(pool.id, restaurantId)
      .then((res) => !cancelled && setItems(res))
      .catch((e) => {
        if (!cancelled) {
          setItems([]);
          setProblem(e.message);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [pool.id, restaurantId]);

  const rowOf = Object.fromEntries((entry.restaurants || []).map((r) => [r.id, r]));
  const closed = (id) => rowOf[id] && (rowOf[id].state !== 'OPEN' || rowOf[id].full);
  const chipNote = (r) => {
    const row = rowOf[r.id];
    if (!row) return `${r.deliveryTimeMinutes} min`;
    if (row.state === 'SENT') return `Order sent ${row.sentAt}`;
    if (row.state !== 'OPEN') return `Closed ${row.cutoff}`;
    if (row.full) return `Full for ${entry.times.start}`;
    return `Orders close in ${row.closesInMinutes} min`;
  };

  return (
    <div className="space-y-2">
      <div className="text-xs font-semibold text-slate-600">
        Each restaurant closes on its own clock: window start minus its cook time, ride and a buffer. An extra restaurant unlocks
        when 2 people order from it, and only they pay its pickup.
      </div>
      <div className="flex gap-2 overflow-x-auto pb-1">
        {curatedRestaurants.map((r) => (
          <button
            key={r.id}
            type="button"
            disabled={closed(r.id)}
            aria-pressed={r.id === restaurantId}
            onClick={() => setRestaurantId(r.id)}
            className={`shrink-0 cursor-pointer rounded-xl border px-3 py-2 text-left disabled:cursor-not-allowed disabled:opacity-40 ${
              r.id === restaurantId ? 'border-[#FC8019] bg-orange-50' : 'border-slate-200 bg-white'
            }`}
          >
            <div className="text-xs font-bold text-slate-900">{r.name}</div>
            <div className={`text-[11px] ${closed(r.id) ? 'text-rose-700' : 'text-slate-500'}`}>{chipNote(r)}</div>
            {rowOf[r.id]?.members > 0 && <div className="text-[11px] text-slate-500">{rowOf[r.id].members} ordering</div>}
          </button>
        ))}
      </div>
      {problem && <p className="text-xs text-rose-700">{problem}</p>}
      {closed(restaurantId) && (
        <p className="text-xs text-amber-900">
          {rowOf[restaurantId].full
            ? `${rowOf[restaurantId].name} is full for this window. Other restaurants are still open.`
            : `${rowOf[restaurantId].name} has closed for this window. Pick another restaurant, the next window, or normal delivery.`}
        </p>
      )}
      <ul className="max-h-56 divide-y divide-slate-100 overflow-y-auto rounded-xl border border-slate-200">
        {items.map((item) => (
          <li key={item.id} className="flex items-center justify-between gap-3 px-3 py-2 text-sm">
            <span className="flex items-center gap-2 text-slate-800">
              <span
                className={`h-2 w-2 rounded-full ${item.veg ? 'bg-emerald-600' : 'bg-rose-600'}`}
                aria-label={item.veg ? 'Veg' : 'Non-veg'}
              />
              {item.name}
            </span>
            <span className="flex items-center gap-3">
              <span className="font-semibold text-slate-900">{rupees(item.priceInr)}</span>
              <Button
                small
                disabled={busy || closed(restaurantId)}
                aria-label={`Add ${item.name} for ${persona.name}`}
                onClick={() =>
                  run(() =>
                    api.huddleAddItem(pool.id, {
                      memberId: persona.id,
                      memberName: persona.name,
                      menuItemId: item.id,
                      quantity: 1,
                    })
                  )
                }
              >
                <Plus className="h-3.5 w-3.5" /> Add
              </Button>
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}

function OrderLines({ entry, run, busy }) {
  const { pool, lines, members, pending } = entry;
  const feeOf = Object.fromEntries(members.map((m) => [m.memberId, m]));
  const isWaiting = (l) => pending.some((p) => p.memberId === l.memberId && p.restaurantId === l.restaurantId);
  const real = lines.filter((l) => !l.simulated);
  const simulated = lines.length - real.length;
  const restaurantOpen = (id) => (entry.restaurants || []).find((r) => r.id === id)?.state !== 'LOCKED'
    && (entry.restaurants || []).find((r) => r.id === id)?.state !== 'SENT';
  return (
    <div className="space-y-1.5">
      <div className="text-xs font-semibold text-slate-600">Orders in this window</div>
      {real.length === 0 && simulated === 0 && (
        <p className="text-sm text-slate-500">Nothing yet. Add a dish above or type it in the chat.</p>
      )}
      {real.map((l) => (
        <div key={l.id} className="flex items-center justify-between gap-3 rounded-xl bg-slate-50 px-3 py-2 text-sm">
          <div>
            <span className="font-bold text-slate-900">{l.memberName}</span> · {l.quantity}× {l.itemName}
            {l.notes && <span className="text-slate-500"> ({l.notes})</span>}
            <div className="text-[11px] text-slate-500">
              {l.restaurantName}
              {l.secondRestaurant && !isWaiting(l) && ' · extra restaurant, same delivery'}
              {l.unavailable && <span className="font-semibold text-rose-700"> · no longer available</span>}
              {isWaiting(l) && <span className="font-semibold text-amber-800"> · waiting for 1 more person</span>}
              {pool.status !== 'FALLBACK' && !isWaiting(l) && feeOf[l.memberId] && ` · delivery ${rupees(feeOf[l.memberId].feeInr)}`}
              {pool.status !== 'FALLBACK' && !isWaiting(l) && feeOf[l.memberId]?.savesInr < 0 && (
                <span className="text-amber-800"> · joining doesn’t save money right now</span>
              )}
            </div>
          </div>
          <div className="flex items-center gap-2">
            <span className="font-semibold">{rupees(l.lineTotalInr)}</span>
            {pool.status === 'OPEN' && restaurantOpen(l.restaurantId) && (
              <button
                type="button"
                disabled={busy}
                aria-label={`Remove ${l.itemName} for ${l.memberName}`}
                onClick={() => run(() => api.huddleRemoveLine(pool.id, l.id))}
                className="cursor-pointer text-slate-400 hover:text-rose-600"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            )}
          </div>
        </div>
      ))}
      {simulated > 0 && (
        <p className="rounded-xl border border-dashed border-slate-300 px-3 py-2 text-xs text-slate-500">
          + {simulated} simulated neighbour order{simulated > 1 ? 's' : ''}
        </p>
      )}
    </div>
  );
}

export default function WindowCard({ entry, persona, run, busy }) {
  const { pool, times } = entry;
  const open = pool.status === 'OPEN';
  return (
    <Card
      title={`${pool.gateName} · ${pool.windowLabel}`}
      aside={
        <div className="flex flex-wrap gap-1.5">
          <Badge tone={STATUS_TONE[pool.status] || 'neutral'}>{pool.status}</Badge>
          <SourceBadge source={pool.dataSource} />
        </div>
      }
    >
      <p className="text-sm text-slate-600">
        Last restaurant closes <strong>{times.cutoff}</strong>. Needs {pool.minPoolSize} students by then; no upper limit.{' '}
        <strong>
          Arrives {times.start}–{times.end} or {rupees(pool.promisedCreditInr)} credit
        </strong>{' '}
        <span className="text-slate-500">(proposed promise).</span>
        {pool.triggerSource === 'MESS_GAP' && (
          <span className="text-slate-500"> Opened by the mess rating; about {pool.expectedJoinsForecast} joins expected (rule of thumb).</span>
        )}
      </p>

      <ClockBar entry={entry} run={run} busy={busy} />
      {pool.status !== 'FALLBACK' && (open || entry.members.some((m) => m.memberId === persona.id)) && (
        <FeeMeter entry={entry} persona={persona} />
      )}
      {!open && pool.status !== 'FALLBACK' && !entry.members.some((m) => m.memberId === persona.id) && (
        <p className="rounded-xl bg-slate-50 px-3 py-2 text-sm text-slate-700">
          Orders for this window have closed. Join the next window, or order normally.
        </p>
      )}
      {open && <MenuPicker entry={entry} persona={persona} run={run} busy={busy} />}
      <OrderLines entry={entry} run={run} busy={busy} />
    </Card>
  );
}
