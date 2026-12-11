import React, { useEffect, useState } from 'react';
import { CheckCircle2, Clock, KeyRound, ShieldCheck, UserCheck } from 'lucide-react';
import { api } from '../../services/api';
import QrCodeSvg from '../QrCodeSvg';
import { Badge, Button, Card, SimulatedNote, rupees } from './ui';

export function RunsCard({ entry }) {
  const { pool, cookSchedules, economics, runPlan, hostOrders = [] } = entry;
  if (!pool.tripsAfter || pool.status === 'FALLBACK') return null;
  const split = hostOrders.filter((o) => o.parts > 1);
  const solverName = {
    OR_TOOLS: 'OR-Tools',
    GREEDY_FALLBACK: 'Greedy fallback',
    OFFLINE_ESTIMATE: 'Offline estimate (optimiser not running)',
  }[pool.solver];
  return (
    <Card title="Rider plan" aside={solverName && <Badge>{solverName}</Badge>}>
      <div className="grid grid-cols-3 gap-2 text-center">
        <Stat label="Deliveries today" value={pool.tripsBefore} />
        <Stat label="Pooled runs" value={pool.tripsAfter} />
        <Stat label="Trips saved" value={pool.tripsSaved} />
      </div>
      {cookSchedules.length > 0 && (
        <ul className="space-y-1.5 text-sm">
          {cookSchedules.map((c, i) => (
            <li key={`${c.restaurant_id}-${i}`} className="flex flex-wrap justify-between gap-2 rounded-xl bg-slate-50 px-3 py-2">
              <span className="font-semibold text-slate-900">{c.restaurant_name}</span>
              <span className="text-slate-600">
                Start cooking {c.start_cooking_str} · pickup {c.pickup_arrival_str}
              </span>
            </li>
          ))}
        </ul>
      )}
      {runPlan && (
        <p className="text-xs text-slate-600">
          {runPlan.pickups} restaurant pickups, {runPlan.runs} rider run{runPlan.runs === 1 ? '' : 's'} of up to{' '}
          {runPlan.bagCapacity} orders each. A bigger window adds runs to this same window; nobody is turned away.
        </p>
      )}
      {split.length > 0 && (
        <div className="space-y-1 rounded-xl border border-dashed border-slate-300 p-2.5 text-xs text-slate-600">
          <div className="font-semibold text-slate-800">
            Host orders <Badge tone="amber">Demo constraint</Badge>
          </div>
          <p>
            The prototype orders through one Swiggy account, one restaurant per cart, up to ₹1,000 a cart, so this window is
            placed as several host orders. Same window, same gate, same fees.
          </p>
          <ul className="space-y-0.5">
            {split.map((o) => (
              <li key={`${o.restaurantId}-${o.part}`}>
                {o.restaurantName} · order {o.part} of {o.parts} · {o.members} student{o.members === 1 ? '' : 's'} · {rupees(o.totalInr)}
              </li>
            ))}
          </ul>
        </div>
      )}
      {economics && <Money economics={economics} />}
      <SimulatedNote>
        {pool.payoutBreakdown}
        {pool.routeApproximate ? ' Restaurant positions are approximated from distance.' : ''}
      </SimulatedNote>
    </Card>
  );
}

export function Money({ economics: e }) {
  const saved = e.studentsSavedInr;
  return (
    <div className="space-y-3 border-t border-slate-100 pt-3 text-sm">
      <div className="grid grid-cols-2 gap-2">
        <Tile
          label="Students save vs ordering alone"
          value={saved === null ? 'Not known' : saved > 0 ? rupees(saved) : 'No saving'}
          note={
            saved === null
              ? 'Needs real Swiggy prices'
              : e.membersPayingMore > 0
                ? `${e.membersPayingMore} of ${e.membersCompared} pay more than alone; netted off`
                : `across ${e.membersCompared} students`
          }
        />
        <Tile
          label="Delivery cost (illustrative)"
          value={rupees(e.deliveryCostInr)}
          note={e.deliveryCostFormula}
        />
        <Tile label="Rider payout" value={rupees(e.riderPayInr)} note={e.riderPayFormula} />
        <Tile
          label="Swiggy delivery surplus"
          value={rupees(e.swiggyDeliverySurplusInr)}
          note="Fees collected minus rider payout, runner reward and credits"
        />
      </div>
      <div className="space-y-1">
        <Row label={`Delivery cost alone (${e.soloTrips} × ${rupees(e.soloTripCostInr)})`} value={rupees(e.soloDeliveryCostInr)} />
        <Row label="Pooled delivery fees collected" value={rupees(e.feesCollectedInr)} />
        <Row label="Rider payout" value={`− ${rupees(e.riderPayInr)}`} />
        {e.runnerRewardInr > 0 && <Row label="Floor runner reward" value={`− ${rupees(e.runnerRewardInr)}`} />}
        {e.creditsInr > 0 && <Row label="Late credits" value={`− ${rupees(e.creditsInr)}`} />}
        <Row bold label="Swiggy delivery surplus" value={rupees(e.swiggyDeliverySurplusInr)} />
        <Row label={`Platform fees (${e.members} orders)`} value={rupees(e.platformFeesInr)} />
        <Row label="Restaurant commission (estimate)" value={rupees(e.commissionInr)} />
      </div>
      <p className="text-[11px] text-slate-500">
        Each student pays the larger of the ₹{e.floorFeeInr ?? 15} floor and their solo fee minus {e.memberSavingSharePct}% of the
        saving pooling creates for them; Swiggy keeps the rest. {e.membersAtFloor > 0 && `${e.membersAtFloor} at the floor. `}
        {e.label}.
      </p>
      <p className="text-[11px] text-slate-500">{e.commissionLabel}</p>
    </div>
  );
}

function Tile({ label, value, note }) {
  return (
    <div className="rounded-xl border border-slate-200 p-3">
      <div className="text-[11px] text-slate-500">{label}</div>
      <div className="font-display text-xl font-extrabold text-slate-900">{value}</div>
      <div className="text-[11px] text-slate-500">{note}</div>
    </div>
  );
}

function Stat({ label, value }) {
  return (
    <div className="rounded-xl border border-slate-200 p-3">
      <div className="font-display text-2xl font-extrabold text-slate-900">{value}</div>
      <div className="text-[11px] text-slate-500">{label}</div>
    </div>
  );
}

function Row({ label, value, bold }) {
  return (
    <div className={`flex justify-between gap-3 ${bold ? 'font-bold text-slate-900' : 'text-slate-600'}`}>
      <span>{label}</span>
      <span>{value}</span>
    </div>
  );
}

export function PayCard({ entry, host, run, busy }) {
  const { payments } = entry;
  if (!payments.length) return null;
  const refundedIds = new Set((entry.memberStates || []).filter((m) => m.status === 'REFUNDED').map((m) => m.memberId));
  const live = payments.filter((p) => p.status !== 'EXPIRED' && !refundedIds.has(p.memberId));
  const confirmed = payments.filter((p) => p.status === 'HOST_CONFIRMED').length;
  const payByOf = Object.fromEntries((entry.memberStates || []).map((m) => [m.memberId, m.payBy]));
  return (
    <Card
      title={`Split pay · ${confirmed}/${live.length} confirmed`}
      aside={<Badge tone="dark">Dry run: order not placed</Badge>}
    >
      <p className="rounded-xl bg-amber-50 px-3 py-2 text-xs text-amber-950">
        Each student has {entry.payWindowMinutes || 5} minutes after their restaurant's cutoff to pay. Anyone unpaid is dropped
        before the order is sent, and the host is told. Payment is confirmed by the host, not verified automatically.
        {host?.placeholderVpa && ' These demo QR codes use a placeholder UPI ID, so no money can move.'}
      </p>
      <div className="grid gap-3 sm:grid-cols-2">
        {payments.map((p) => (
          <div key={p.id} className="flex items-center gap-3 rounded-xl border border-slate-200 p-3">
            <QrCodeSvg value={p.upiDeepLink} size={92} />
            <div className="min-w-0 space-y-1 text-xs">
              <div className="text-sm font-bold text-slate-900">{p.memberName}</div>
              <div className="text-slate-500">
                Food {rupees(p.foodSubtotalInr)} + delivery {rupees(p.deliveryShareInr)} + platform {rupees(p.platformFeeInr)}
              </div>
              <div className="font-display text-base font-extrabold text-[#FC8019]">{rupees(p.totalPayableInr)}</div>
              {p.status === 'PENDING' && payByOf[p.memberId] && <div className="text-amber-900">Pay by {payByOf[p.memberId]}</div>}
              {p.status === 'EXPIRED' && <Badge tone="rose">Not paid in time: dropped</Badge>}
              {refundedIds.has(p.memberId) && <Badge tone="amber">Refunded</Badge>}
              <a href={p.upiDeepLink} className="block font-semibold text-slate-600 underline">
                Open in UPI app
              </a>
              {p.status === 'PENDING' && (
                <Button small disabled={busy} onClick={() => run(() => api.huddleUpdatePayment(p.id, 'MARKED_PAID'))}>
                  I paid
                </Button>
              )}
              {p.status === 'MARKED_PAID' && !refundedIds.has(p.memberId) && (
                <Button small variant="dark" disabled={busy} onClick={() => run(() => api.huddleUpdatePayment(p.id, 'HOST_CONFIRMED'))}>
                  Host: confirm receipt
                </Button>
              )}
              {p.status === 'HOST_CONFIRMED' && (
                <Badge tone="green">
                  <CheckCircle2 className="h-3 w-3" /> Host confirmed
                </Badge>
              )}
            </div>
          </div>
        ))}
      </div>
    </Card>
  );
}

const BAG_LOCATION = {
  WITH_RIDER: 'With the rider',
  AT_GATE: 'Ready at gate',
  WITH_DELEGATE: 'With your delegate',
  WITH_RUNNER: 'With the floor runner',
  ON_SHELF: 'On the gate shelf',
};

function formatDuration(totalSeconds) {
  const s = Math.max(0, Math.floor(totalSeconds));
  const m = Math.floor(s / 60);
  const rem = s % 60;
  return `${m}m ${String(rem).padStart(2, '0')}s`;
}

export function CollectCard({ entry, persona, run, busy }) {
  const { pool, handovers = [], credits, times, pickupGraceMinutes = 5, runner } = entry;
  const [codes, setCodes] = useState({});
  const [nowMs, setNowMs] = useState(() => Date.now());

  const arrived = Boolean(times.arrived);
  const totalBags = handovers.length;
  const collectedCount = handovers.filter((h) => h.status === 'COLLECTED').length;
  const allCollected = totalBags > 0 && collectedCount === totalBags;

  useEffect(() => {
    if (!arrived || allCollected || !pool.arrivedAt) return undefined;
    setNowMs(Date.now());
    const id = setInterval(() => setNowMs(Date.now()), 1000);
    return () => clearInterval(id);
  }, [arrived, allCollected, pool.arrivedAt]);

  if (!['ORDERED', 'DISPATCHED', 'DELIVERED', 'CREDITED'].includes(pool.status)) return null;

  const arrivedAtMs = pool.arrivedAt
    ? typeof pool.arrivedAt === 'number'
      ? pool.arrivedAt * 1000
      : new Date(pool.arrivedAt).getTime()
    : null;
  const simOffsetSec = (pool.simClockOffsetMinutes || 0) * 60;
  const realElapsedSec = arrivedAtMs ? Math.max(0, Math.floor((nowMs - arrivedAtMs) / 1000)) : 0;
  const elapsedSec = realElapsedSec + simOffsetSec;
  const elapsedWholeMins = Math.floor(elapsedSec / 60);
  const graceSec = pickupGraceMinutes * 60;
  const graceOver = elapsedWholeMins >= pickupGraceMinutes;

  return (
    <Card
      title={`Collect at the gate · ${collectedCount}/${totalBags} picked up`}
      aside={
        <Badge tone={allCollected ? 'green' : 'amber'}>
          {pickupGraceMinutes}-min grace · no late fee
        </Badge>
      }
    >
      <div className="flex flex-wrap gap-2">
        {pool.status === 'ORDERED' && (
          <Button variant="dark" disabled={busy} onClick={() => run(() => api.huddleDispatch(pool.id))}>
            Rider picks up
          </Button>
        )}
        {pool.status === 'DISPATCHED' && !arrived && (
          <>
            <Button variant="dark" disabled={busy} onClick={() => run(() => api.huddleArrive(pool.id, 0))}>
              Rider arrives on time
            </Button>
            <Button disabled={busy} onClick={() => run(() => api.huddleArrive(pool.id, 15))}>
              Rider arrives 15 min late
            </Button>
          </>
        )}
      </div>

      <p className="rounded-xl bg-slate-50 px-3 py-2 text-xs text-slate-700">
        Each student collects their own bag with a private 4-digit secret code to prevent theft among strangers. If you
        entrust a friend in the group, the code is sent privately to them right away (and rotates automatically if you
        revoke or change delegates); your delegate is your floor runner. The rider waits a{' '}
        <strong>{pickupGraceMinutes}-min grace period</strong>, then hands any uncollected bag to your delegate, the floor
        runner, or the gate shelf. There is no late-pickup fee.
        {runner && (
          <>
            {' '}
            Floor runner: <strong>{runner.memberName}</strong>
            {runner.rewardInr > 0 && ` (proposed reward ${rupees(runner.rewardInr)})`}.
          </>
        )}
      </p>

      {arrived && (
        <div className="space-y-2 rounded-xl border border-slate-200 bg-slate-50 p-3 text-xs">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="text-sm text-slate-800">
              Arrived <strong>{times.arrived}</strong>
              {pool.status === 'CREDITED' ? `, after the ${times.end} window end.` : '.'}
              {allCollected && ' Every bag has been verified and collected.'}
            </span>
            {!allCollected && (arrivedAtMs || simOffsetSec > 0) && (
              <Badge tone={graceOver ? 'amber' : 'green'}>
                <Clock className="h-3 w-3" />
                {graceOver
                  ? `Elapsed ${formatDuration(elapsedSec)} · grace over, bags moved on`
                  : `Elapsed ${formatDuration(elapsedSec)} · Grace ${formatDuration(graceSec - elapsedSec)} left`}
              </Badge>
            )}
          </div>
          {!allCollected && (
            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 pt-2">
              <span className="text-[11px] text-slate-500">
                Simulator controls (demo only — in production, time is server/GPS-locked so neither student nor rider can
                adjust it):
              </span>
              <Button small disabled={busy} onClick={() => run(() => api.huddleSimulateWait(pool.id, 2))}>
                Simulator: advance clock +2m
              </Button>
            </div>
          )}
        </div>
      )}
      {credits.length > 0 && (
        <p className="rounded-xl bg-rose-50 px-3 py-2 text-sm font-semibold text-rose-800">
          Late credit (proposed): {credits.map((c) => `${c.memberName} ${rupees(c.amountInr)}`).join(', ')}
        </p>
      )}

      <div className="space-y-2.5">
        {handovers.map((h) => {
          const isOwner = h.memberId === persona.id;
          const isTrustedDelegate = h.trustedMemberId === persona.id;
          const isCollected = h.status === 'COLLECTED';
          const otherMembers = handovers.filter((other) => other.memberId !== h.memberId);
          const enteredCode = codes[h.memberId] ?? '';
          const collectorMemberId = h.trustedMemberId || h.memberId;

          return (
            <div key={h.id} className="space-y-2 rounded-xl border border-slate-200 bg-white p-3 text-xs">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <span className="text-sm font-bold text-slate-900">{h.memberName}</span>
                  <span className="ml-2 text-slate-600">{h.itemsSummary}</span>
                </div>
                {isCollected ? (
                  <Badge tone="green">
                    <ShieldCheck className="h-3 w-3" /> Collected by {h.collectedByName}
                  </Badge>
                ) : (
                  <Badge tone={arrived ? 'orange' : 'slate'}>{arrived ? BAG_LOCATION[h.bagLocation] || 'Ready at gate' : 'Waiting for rider'}</Badge>
                )}
              </div>

              {!isCollected && (
                <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-slate-50 px-2.5 py-2">
                  {isOwner ? (
                    <span className="inline-flex flex-wrap items-center gap-1.5 font-semibold text-slate-900">
                      <KeyRound className="h-3.5 w-3.5 text-[#FC8019]" />
                      Your secret code:{' '}
                      <code className="rounded bg-orange-100 px-1.5 py-0.5 font-mono text-sm font-extrabold text-[#B84A00]">
                        {h.secretCode}
                      </code>
                      {h.trustedMemberName && (
                        <span className="text-[11px] font-medium text-emerald-700">
                          (shared privately with {h.trustedMemberName})
                        </span>
                      )}
                    </span>
                  ) : isTrustedDelegate ? (
                    <span className="inline-flex flex-wrap items-center gap-1.5 rounded-md bg-emerald-50 px-2 py-1 font-semibold text-emerald-900">
                      <KeyRound className="h-3.5 w-3.5 text-emerald-700" />
                      Entrusted to you by {h.memberName} — Private code received:{' '}
                      <code className="rounded bg-emerald-100 px-1.5 py-0.5 font-mono text-sm font-extrabold text-emerald-950">
                        {h.secretCode}
                      </code>
                    </span>
                  ) : (
                    <span className="inline-flex items-center gap-1.5 text-slate-500">
                      <KeyRound className="h-3.5 w-3.5" />
                      Secret code: <code className="font-mono font-bold">••••</code> (private to {h.memberName}
                      {h.trustedMemberName ? ` & ${h.trustedMemberName}` : ''})
                    </span>
                  )}

                  {isOwner && otherMembers.length > 0 && (
                    <label className="flex items-center gap-1.5 text-slate-700">
                      <UserCheck className="h-3.5 w-3.5 text-slate-500" />
                      <span>Pickup:</span>
                      <select
                        disabled={busy}
                        value={h.trustedMemberId || ''}
                        onChange={(e) =>
                          run(() =>
                            api.huddleDelegate(pool.id, {
                              memberId: h.memberId,
                              trustedMemberId: e.target.value,
                            })
                          )
                        }
                        className="rounded-lg border border-slate-300 bg-white px-2 py-1 text-xs"
                      >
                        <option value="">Self ({h.memberName})</option>
                        {otherMembers.map((other) => (
                          <option key={other.memberId} value={other.memberId}>
                            Entrust {other.memberName}
                          </option>
                        ))}
                      </select>
                    </label>
                  )}

                  {!isOwner && !isTrustedDelegate && h.trustedMemberName && (
                    <span className="font-semibold text-slate-700">Trusted delegate: {h.trustedMemberName}</span>
                  )}
                </div>
              )}

              {!isCollected && arrived && (
                <div className="flex flex-wrap items-center gap-2 pt-1">
                  <input
                    type="text"
                    inputMode="numeric"
                    maxLength={4}
                    placeholder="Enter 4-digit code"
                    value={enteredCode}
                    onChange={(e) =>
                      setCodes((prev) => ({ ...prev, [h.memberId]: e.target.value.replace(/\D/g, '').slice(0, 4) }))
                    }
                    className="w-36 rounded-lg border border-slate-300 px-2.5 py-1.5 font-mono text-xs"
                    aria-label={`Secret code for ${h.memberName}`}
                  />
                  <Button
                    small
                    variant="primary"
                    disabled={busy || enteredCode.length !== 4}
                    onClick={() =>
                      run(() =>
                        api.huddleVerifyPickup(pool.id, {
                          memberId: h.memberId,
                          code: enteredCode,
                          collectorMemberId,
                        })
                      )
                    }
                  >
                    Verify &amp; hand over
                  </Button>
                </div>
              )}

              {isCollected && (
                <div className="text-slate-600">
                  Picked up {h.delayMinutes > 0 ? `${h.delayMinutes} min after the rider arrived` : 'on time'}. No late fee.
                </div>
              )}
            </div>
          );
        })}
      </div>
      <SimulatedNote>
        Rider movement, arrival time and the secret-code handover are simulated.
      </SimulatedNote>
    </Card>
  );
}
