import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Check, RotateCcw } from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';
import ChatPanel from '../components/huddle/ChatPanel';
import WindowCard from '../components/huddle/WindowCard';
import { CollectCard, PayCard, RunsCard } from '../components/huddle/AfterCutoff';
import { MemberStatusCard } from '../components/huddle/MemberStatus';
import { Button, Card, rupees } from '../components/huddle/ui';

const PERSONAS = [
  { id: 'STU-ROHITH', name: 'Rohith' },
  { id: 'STU-MOBINA', name: 'Mobina' },
  { id: 'STU-SNEHA', name: 'Sneha' },
  { id: 'STU-MEGHANA', name: 'Meghana' },
  { id: 'STU-SAITEJA', name: 'Sai Teja' },
  { id: 'STU-POOJA', name: 'Pooja' },
];

const STEPS = ['Mess vote', 'Order', 'Cutoff', 'Pay', 'Collect'];

function stepFor(entry) {
  if (!entry) return 0;
  const { pool, payments, memberStates = [] } = entry;
  const payDue = memberStates.some((m) => m.status === 'CONFIRMED');
  const paid = memberStates.some((m) => !String(m.memberId).startsWith('SIM-') && m.status === 'PAID');
  if (pool.status === 'OPEN') return payDue || paid ? 3 : 1;
  if (['CUTOFF', 'OPTIMISED'].includes(pool.status)) return payDue ? 3 : 2;
  if (['FALLBACK', 'CANCELLED'].includes(pool.status)) return 2;
  if (pool.status === 'ORDERED' && payments.some((p) => p.status === 'PENDING')) return 3;
  if (
    pool.status === 'DELIVERED' ||
    pool.runnerStatus === 'COLLECTED' ||
    (entry.handovers?.length > 0 && entry.handovers.every((h) => h.status === 'COLLECTED'))
  ) {
    return 5;
  }
  return 4;
}

function Stepper({ current }) {
  return (
    <ol className="flex flex-wrap gap-2" aria-label="Progress">
      {STEPS.map((label, i) => (
        <li
          key={label}
          aria-current={i === current ? 'step' : undefined}
          className={`flex flex-1 items-center gap-2 rounded-xl border px-3 py-2 text-xs font-semibold ${
            i < current
              ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
              : i === current
                ? 'border-[#FC8019] bg-white text-slate-900'
                : 'border-slate-200 bg-white text-slate-400'
          }`}
        >
          <span className="flex h-5 w-5 items-center justify-center rounded-full bg-white text-[11px] ring-1 ring-current">
            {i < current ? <Check className="h-3 w-3" /> : i + 1}
          </span>
          {label}
        </li>
      ))}
    </ol>
  );
}

function SwiggySource({ catalog, run, busy }) {
  const { mcpStatus } = useApp();
  const [addresses, setAddresses] = useState([]);

  useEffect(() => {
    if (!mcpStatus.connected) return;
    api
      .mcpAddresses()
      .then((res) => setAddresses(res.dataSource === 'SWIGGY_MCP_LIVE' ? res.addresses || [] : []))
      .catch(() => setAddresses([]));
  }, [mcpStatus.connected]);

  if (!mcpStatus.connected) {
    return (
      <p className="text-xs text-slate-500">
        Swiggy is not connected, so windows use sample data. <a className="font-semibold underline" href="/mcp">Connect Swiggy</a>
      </p>
    );
  }
  return (
    <label className="flex flex-wrap items-center gap-2 text-xs text-slate-600">
      Deliver new windows to
      <select
        disabled={busy}
        value={catalog?.addressId || ''}
        onChange={(e) => {
          const picked = addresses.find((a) => a.id === e.target.value);
          run(() => api.huddleSelectAddress(picked?.id || '', picked?.addressTag || picked?.addressLine || ''));
        }}
        className="max-w-xs rounded-lg border border-slate-300 bg-white px-2 py-1"
      >
        <option value="">Sample data (no live address)</option>
        {addresses.map((a) => (
          <option key={a.id} value={a.id}>
            {a.addressTag || a.addressLine}
          </option>
        ))}
      </select>
      {catalog?.lastError && <span className="text-rose-700">{catalog.lastError}</span>}
    </label>
  );
}

/** The one thing to do next for the selected window. */
export function NextStep({ entry, state, run, busy }) {
  if (!entry) {
    const votes = state.messRatings.length;
    return (
      <Card title="Start with tonight's mess dinner">
        <p className="text-sm text-slate-600">
          A window opens by itself when at least {state.messMinVotes} students vote and the average is {state.messThreshold} or
          lower. So far: {votes} vote{votes === 1 ? '' : 's'}
          {votes ? `, average ${state.messAverageRating}` : ''}. Just chat about it, for example “mess food is terrible today”, from two different students.
        </p>
        <ul className="list-inside list-disc text-sm text-slate-700">
          {state.messMenu.map((d) => (
            <li key={d}>{d}</li>
          ))}
        </ul>
        <p className="text-[11px] text-slate-500">Mess menu and ratings are sample data.</p>
      </Card>
    );
  }
  const { pool, lines, times, quotes } = entry;
  if (pool.status === 'FALLBACK' || pool.status === 'CANCELLED') {
    return (
      <Card title="Too few joined by cutoff">
        <p className="text-sm text-slate-700">
          {pool.fallbackReason || 'Fewer than the minimum joined.'} Each student chooses below: normal delivery at the price shown,
          or cancel for free.
        </p>
      </Card>
    );
  }
  if (!['OPEN', 'CUTOFF', 'OPTIMISED'].includes(pool.status)) return null;
  const empty = lines.length === 0;
  const payDue = (entry.memberStates || []).some((m) => m.status === 'CONFIRMED');
  const anyLocked = (entry.restaurants || []).some((r) => r.state !== 'OPEN' && r.members > 0);
  const realMembers = (entry.memberStates || []).filter((m) => !String(m.memberId).startsWith('SIM-'));
  const allPaid = realMembers.length > 0 && realMembers.every((m) => ['PAID', 'PREPARING', 'ON_THE_WAY'].includes(m.status));
  const stillOpen = (entry.restaurants || []).filter((r) => r.state === 'OPEN');
  const payBys = [...new Set(realMembers.filter((m) => m.payBy).map((m) => m.payBy))];
  const waitingFor = [];
  if (payDue) waitingFor.push(`payments (due by ${payBys.join(', ')})`);
  else if (allPaid && payBys.length) waitingFor.push(`the pay window to end (${payBys.join(', ')}), then each restaurant's order is sent`);
  if (stillOpen.length) {
    waitingFor.push(
      `${stillOpen.map((r) => `${r.name} (closes ${r.cutoff})`).join(', ')} to close; rider runs are planned once every restaurant has closed`,
    );
  }
  return (
    <Card title={pool.status === 'OPEN' && !anyLocked ? 'Next: restaurants close one by one' : 'Next: pay, then orders go out'}>
      <p className="text-xs text-slate-600">
        Each restaurant locks at its own cutoff and its list is sent whatever the headcount. Confirmed students then have{' '}
        {entry.payWindowMinutes || 5} minutes to pay; anyone unpaid is dropped before the order is sent.
      </p>
      {anyLocked && pool.status === 'OPEN' && (
        <div className="rounded-xl border border-orange-200 bg-orange-50 px-3 py-2 text-sm text-orange-950">
          {allPaid && <p className="font-semibold">Everyone has paid. Nothing more to do but move the clock.</p>}
          {waitingFor.length > 0 && <p>Waiting for: {waitingFor.join('; and ')}.</p>}
          <p className="mt-1 text-xs text-orange-900">
            The window runs on a simulated clock. Press the orange button repeatedly: each press jumps to the next event, until
            the rider runs and money breakdown appear.
          </p>
        </div>
      )}
      <div className="flex flex-wrap gap-2">
        {pool.status === 'OPEN' && (
          <>
            <Button variant="primary" disabled={busy || empty || !times.nextEvent} onClick={() => run(() => api.huddleNextEvent(pool.id))}>
              Skip to next event{times.nextEvent ? ` (${times.nextEvent})` : ''}
            </Button>
            <Button disabled={busy} onClick={() => run(() => api.huddleSimJoins(pool.id, 4))}>
              Add 4 simulated neighbours
            </Button>
          </>
        )}
        {payDue && (
          <Button disabled={busy} onClick={() => run(() => api.huddlePayAll(pool.id))}>
            Demo: everyone pays
          </Button>
        )}
        {['CUTOFF', 'OPTIMISED'].includes(pool.status) && (
          <Button variant="primary" disabled={busy} onClick={() => run(() => api.huddleConfirmDryRun(pool.id))}>
            Close pay window and send orders (dry run)
          </Button>
        )}
        {pool.dataSource === 'SWIGGY_MCP_LIVE' && (
          <Button
            disabled={busy || empty}
            onClick={() => {
              if (window.confirm('For each person, this puts their items in your Swiggy cart, reads the price, then empties the cart. Continue?')) {
                run(() => api.huddleQuote(pool.id, false));
              }
            }}
          >
            Get real solo prices
          </Button>
        )}
      </div>
      {quotes.map((q) => (
        <div key={`${q.memberId}-${q.restaurantId}`} className="rounded-xl bg-emerald-50 px-3 py-2 text-sm">
          <strong>{q.memberName}, {q.restaurantName}</strong>: items {rupees(q.itemTotalInr)}, delivery {rupees(q.deliveryChargeInr)}, taxes and charges{' '}
          {rupees(q.taxesAndChargesInr)}, to pay <strong>{rupees(q.toPayInr)}</strong> (from Swiggy)
          {q.overCartCap && <span className="text-rose-700"> · over the ₹1,000 cart limit</span>}
        </div>
      ))}
      <p className="text-[11px] text-slate-500">No order is ever placed from this prototype.</p>
    </Card>
  );
}

export default function HuddleChatPage() {
  const [state, setState] = useState(null);
  const [persona, setPersona] = useState(PERSONAS[0]);
  const [selectedId, setSelectedId] = useState(null);
  const [pending, setPending] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const known = useRef(new Set());

  const apply = useCallback((next) => {
    // Jump to a window that has just appeared.
    const fresh = next.pools.filter((p) => !known.current.has(p.pool.id));
    if (fresh.length) setSelectedId(fresh[fresh.length - 1].pool.id);
    known.current = new Set(next.pools.map((p) => p.pool.id));
    setPending(next.pendingDisambiguation || null);
    setState(next);
  }, []);

  const run = useCallback(
    async (fn) => {
      setBusy(true);
      setError('');
      try {
        apply(await fn());
      } catch (e) {
        setError(e.message || 'Something went wrong');
      } finally {
        setBusy(false);
      }
    },
    [apply]
  );

  useEffect(() => {
    run(() => api.huddleState());
  }, [run]);

  if (!state) {
    return (
      <div className="mx-auto max-w-7xl px-4 py-16 text-center text-sm text-slate-500">
        {error ? `Can't reach the backend: ${error}` : 'Loading…'}
      </div>
    );
  }

  const entry = state.pools.find((p) => p.pool.id === selectedId) || state.pools[state.pools.length - 1] || null;

  const send = (text, speaker = persona) =>
    run(() =>
      api.huddleChatCommand({
        memberId: speaker.id,
        memberName: speaker.name,
        poolId: entry?.pool.id || null,
        text,
      })
    );

  const playLine = (line) => {
    const speaker = PERSONAS.find((p) => p.name === line.who);
    setPersona(speaker);
    send(line.text, speaker);
  };

  const pick = (item) =>
    run(() =>
      api.huddleAddItem(pending.poolId, {
        memberId: pending.memberId,
        memberName: pending.memberName,
        menuItemId: item.id,
        quantity: pending.quantity,
        notes: pending.notes,
      })
    );

  return (
    <div className="mx-auto max-w-7xl space-y-4 px-4 py-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="space-y-1">
          <h1 className="font-display text-2xl font-extrabold text-slate-900">Huddle Windows</h1>
          <p className="text-sm text-slate-600">One shared delivery to the hostel gate. The more who join, the less each pays.</p>
          <SwiggySource catalog={state.catalog} run={run} busy={busy} />
        </div>
        <div className="flex flex-wrap gap-2">
          <Button small disabled={busy} onClick={() => run(() => api.huddleTriggerHundred())}>
            Show a 100-person window
          </Button>
          <Button small disabled={busy} onClick={() => run(() => api.huddleTriggerMissed())}>
            Show a late window
          </Button>
          <Button small disabled={busy} onClick={() => run(() => api.huddleTriggerFallback())}>
            Show a too-small window
          </Button>
          <Button small disabled={busy} onClick={() => run(() => api.huddleReset())}>
            <RotateCcw className="h-3.5 w-3.5" /> Reset
          </Button>
        </div>
      </div>

      <Stepper current={stepFor(entry)} />

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm font-semibold text-rose-800">
          {error}
        </div>
      )}

      {state.pools.length > 1 && (
        <div className="flex flex-wrap gap-2" role="tablist" aria-label="Delivery windows">
          {state.pools.map((p) => (
            <button
              key={p.pool.id}
              type="button"
              role="tab"
              aria-selected={p.pool.id === entry.pool.id}
              onClick={() => setSelectedId(p.pool.id)}
              className={`cursor-pointer rounded-xl border px-3 py-1.5 text-xs font-semibold ${
                p.pool.id === entry.pool.id ? 'border-slate-900 bg-slate-900 text-white' : 'border-slate-200 bg-white text-slate-700'
              }`}
            >
              {p.pool.gateName} · {p.times.start} · {p.pool.status}
            </button>
          ))}
        </div>
      )}

      <div className="grid items-start gap-5 lg:grid-cols-[minmax(0,5fr)_minmax(0,7fr)]">
        <ChatPanel
          messages={state.chatMessages}
          personas={PERSONAS}
          persona={persona}
          onPersona={setPersona}
          onSend={(text) => send(text)}
          onScriptLine={playLine}
          pending={pending}
          onPick={pick}
          busy={busy}
        />
        <div className="space-y-4">
          <NextStep entry={entry} state={state} run={run} busy={busy} />
          {entry && (
            <>
              <MemberStatusCard entry={entry} persona={persona} run={run} busy={busy} />
              <PayCard entry={entry} host={state.host} run={run} busy={busy} />
              <CollectCard entry={entry} persona={persona} run={run} busy={busy} />
              <RunsCard entry={entry} />
              <WindowCard key={entry.pool.id} entry={entry} persona={persona} run={run} busy={busy} />
            </>
          )}
        </div>
      </div>
    </div>
  );
}
