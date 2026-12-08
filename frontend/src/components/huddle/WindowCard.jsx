import React, { useEffect, useState } from 'react';
import { Plus, Trash2, Users } from 'lucide-react';
import { api } from '../../services/api';
import { Badge, Button, Card, SourceBadge, rupees } from './ui';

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
          <div>{short > 0 ? `${short} more needed to pool` : 'Pool is on'}</div>
        </div>
      </div>
      {waiting.map((p) => (
        <p key={p.restaurantId} className="rounded-lg bg-amber-100 px-3 py-2 text-xs text-amber-950">
          Your second-restaurant order is waiting for 1 more person. When it unlocks you pay at most{' '}
          <strong>{rupees(p.extraDeliveryInr)}</strong> {mine ? 'more ' : ''}delivery and <strong>{rupees(p.platformFeeInr)}</strong> platform fee.
          Nobody else’s fee changes.
        </p>
      ))}
      <div>
        <div className="mb-1 text-[11px] text-slate-500">If everyone orders from one restaurant</div>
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

  const locked = (id) =>
    pool.secondRestaurantId && id !== pool.primaryRestaurantId && id !== pool.secondRestaurantId;

  return (
    <div className="space-y-2">
      <div className="text-xs font-semibold text-slate-600">
        Restaurants that can reach this window. A second one unlocks when 2 people order from it, and only they pay its pickup.
      </div>
      <div className="flex gap-2 overflow-x-auto pb-1">
        {curatedRestaurants.map((r) => (
          <button
            key={r.id}
            type="button"
            disabled={locked(r.id)}
            aria-pressed={r.id === restaurantId}
            onClick={() => setRestaurantId(r.id)}
            className={`shrink-0 cursor-pointer rounded-xl border px-3 py-2 text-left disabled:cursor-not-allowed disabled:opacity-40 ${
              r.id === restaurantId ? 'border-[#FC8019] bg-orange-50' : 'border-slate-200 bg-white'
            }`}
          >
            <div className="text-xs font-bold text-slate-900">{r.name}</div>
            <div className="text-[11px] text-slate-500">
              {r.deliveryTimeMinutes} min{r.distanceKm ? ` · ${r.distanceKm} km` : ''}
            </div>
          </button>
        ))}
      </div>
      {problem && <p className="text-xs text-rose-700">{problem}</p>}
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
                disabled={busy}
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
              {l.secondRestaurant && !isWaiting(l) && ' · second restaurant, same delivery'}
              {isWaiting(l) && <span className="font-semibold text-amber-800"> · waiting for 1 more person</span>}
              {pool.status !== 'FALLBACK' && !isWaiting(l) && feeOf[l.memberId] && ` · delivery ${rupees(feeOf[l.memberId].feeInr)}`}
              {pool.status !== 'FALLBACK' && !isWaiting(l) && feeOf[l.memberId]?.savesInr < 0 && (
                <span className="text-amber-800"> · joining doesn’t save money right now</span>
              )}
            </div>
          </div>
          <div className="flex items-center gap-2">
            <span className="font-semibold">{rupees(l.lineTotalInr)}</span>
            {pool.status === 'OPEN' && (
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
        Orders close <strong>{times.cutoff}</strong>. Needs {pool.minPoolSize} students.{' '}
        <strong>
          Arrives {times.start}–{times.end} or {rupees(pool.promisedCreditInr)} credit
        </strong>{' '}
        <span className="text-slate-500">(proposed promise).</span>
        {pool.triggerSource === 'MESS_GAP' && (
          <span className="text-slate-500"> Opened by the mess rating; about {pool.expectedJoinsForecast} joins expected (rule of thumb).</span>
        )}
      </p>

      {pool.status !== 'FALLBACK' && <FeeMeter entry={entry} persona={persona} />}
      {open && <MenuPicker entry={entry} persona={persona} run={run} busy={busy} />}
      <OrderLines entry={entry} run={run} busy={busy} />
    </Card>
  );
}
