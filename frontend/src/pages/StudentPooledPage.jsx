import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { RotateCcw, Users } from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';
import WindowCard from '../components/huddle/WindowCard';
import { MemberStatusCard } from '../components/huddle/MemberStatus';
import { CollectCard, PayCard, RunsCard } from '../components/huddle/AfterCutoff';
import { Badge, Button, Card, rupees } from '../components/huddle/ui';
import { NextStep } from './HuddleChatPage';

const TIMES = ['8:30pm', '9pm', '9:30pm', '10pm', '10:30pm', '11pm'];

/**
 * Student Web view of the same pooled windows the Group Chat uses: same pools, same fees, same gate, same data.
 * There is no headcount cap here either; only rider runs, kitchen capacity and the demo cart limit shape a window.
 */
export default function StudentPooledPage() {
  const { activeStudent } = useApp();
  const persona = { id: activeStudent.id, name: activeStudent.name };
  const [state, setState] = useState(null);
  const [selectedId, setSelectedId] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [food, setFood] = useState('biryani');
  const [time, setTime] = useState('9pm');

  const run = useCallback(async (fn) => {
    setBusy(true);
    setError('');
    try {
      setState(await fn());
    } catch (e) {
      setError(e.message || 'Something went wrong');
    } finally {
      setBusy(false);
    }
  }, []);

  useEffect(() => {
    run(() => api.huddleState());
  }, [run]);

  if (!state) {
    return <p className="p-6 text-center text-sm text-slate-500">{error ? `Can't reach the backend: ${error}` : 'Loading windows…'}</p>;
  }

  const pools = state.pools;
  const entry = pools.find((p) => p.pool.id === selectedId) || null;

  const startWindow = () =>
    run(async () => {
      const before = new Set(pools.map((p) => p.pool.id));
      const next = await api.huddleChatCommand({
        memberId: persona.id,
        memberName: persona.name,
        poolId: null,
        text: `/huddle ${food} ${time}`.trim(),
      });
      const fresh = next.pools.find((p) => !before.has(p.pool.id));
      if (fresh) setSelectedId(fresh.pool.id);
      return next;
    });

  return (
    <div className="space-y-4 p-4">
      <div className="space-y-1">
        <div className="flex items-center justify-between gap-2">
          <h1 className="font-display text-xl font-extrabold text-slate-900">Gate windows</h1>
          <Button
            small
            disabled={busy}
            onClick={() =>
              run(async () => {
                setSelectedId(null);
                return api.huddleReset();
              })
            }
          >
            <RotateCcw className="h-3.5 w-3.5" /> Reset demo
          </Button>
        </div>
        <p className="text-sm text-slate-600">
          One shared delivery to your hostel gate. Anyone can join; the more who join, the less each pays. These are the same
          windows as the <Link to="/chat" className="font-semibold text-[#FC8019] underline">group chat</Link>.
        </p>
      </div>

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-sm font-semibold text-rose-800">
          {error}
        </div>
      )}

      {!entry && (
        <>
          <Card title="Open windows">
            {pools.length === 0 && <p className="text-sm text-slate-500">No window yet tonight. Start one below.</p>}
            <ul className="space-y-2">
              {pools.map((p) => {
                const mine = p.members.find((m) => m.memberId === persona.id);
                return (
                  <li key={p.pool.id}>
                    <button
                      type="button"
                      onClick={() => setSelectedId(p.pool.id)}
                      className="w-full cursor-pointer rounded-xl border border-slate-200 bg-white p-3 text-left hover:border-[#FC8019]"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-sm font-bold text-slate-900">
                          {p.pool.gateName} · {p.times.start}
                        </span>
                        <Badge tone={p.pool.status === 'OPEN' ? 'green' : 'neutral'}>{p.pool.status}</Badge>
                      </div>
                      <div className="mt-1 flex flex-wrap items-center gap-3 text-xs text-slate-600">
                        <span className="inline-flex items-center gap-1">
                          <Users className="h-3.5 w-3.5" /> {p.effectiveMembers} joined
                        </span>
                        <span>
                          {mine ? `Your delivery ${rupees(mine.feeInr)}` : `Join for ${rupees(p.joinFeeInr)} delivery`}
                        </span>
                        {p.pool.status === 'OPEN' && <span>Last restaurant closes {p.times.cutoff}</span>}
                      </div>
                    </button>
                  </li>
                );
              })}
            </ul>
          </Card>
          <Card title="Start a window">
            <div className="flex flex-wrap items-end gap-2 text-sm">
              <label className="flex flex-col gap-1 text-xs text-slate-600">
                Food
                <input
                  value={food}
                  onChange={(e) => setFood(e.target.value)}
                  className="w-36 rounded-lg border border-slate-300 px-2 py-1.5 text-sm"
                />
              </label>
              <label className="flex flex-col gap-1 text-xs text-slate-600">
                Arrives at
                <select value={time} onChange={(e) => setTime(e.target.value)} className="rounded-lg border border-slate-300 px-2 py-1.5 text-sm">
                  {TIMES.map((t) => (
                    <option key={t}>{t}</option>
                  ))}
                </select>
              </label>
              <Button variant="primary" disabled={busy} onClick={startWindow}>
                Start window
              </Button>
            </div>
            <p className="text-[11px] text-slate-500">
              Each restaurant closes on its own clock before the window. If fewer than the minimum join by then, you choose normal
              delivery or cancel free.
            </p>
          </Card>
        </>
      )}

      {entry && (
        <div className="space-y-4">
          <Button small onClick={() => setSelectedId(null)}>
            ← All windows
          </Button>
          <WindowCard key={entry.pool.id} entry={entry} persona={persona} run={run} busy={busy} />
          <NextStep entry={entry} state={state} run={run} busy={busy} />
          <MemberStatusCard entry={entry} persona={persona} run={run} busy={busy} />
          <PayCard entry={entry} host={state.host} run={run} busy={busy} />
          <CollectCard entry={entry} persona={persona} run={run} busy={busy} />
          <RunsCard entry={entry} />
        </div>
      )}
    </div>
  );
}
