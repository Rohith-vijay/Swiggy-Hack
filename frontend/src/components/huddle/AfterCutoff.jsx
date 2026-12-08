import React from 'react';
import { CheckCircle2 } from 'lucide-react';
import { api } from '../../services/api';
import QrCodeSvg from '../QrCodeSvg';
import { Badge, Button, Card, SimulatedNote, rupees } from './ui';

export function RunsCard({ entry }) {
  const { pool, cookSchedules, economics } = entry;
  if (!pool.tripsAfter || pool.status === 'FALLBACK') return null;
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
        <Tile label="Delivery cost saved" value={rupees(e.deliveryCostSavedInr)} note={`${e.tripsAvoided} trips avoided`} />
        <Tile label="Rider payout" value={rupees(e.riderPayInr)} note={`${rupees(e.riderPayPerRunInr)} per run`} />
        <Tile label="Swiggy earns" value={rupees(e.swiggyEarnsInr)} note={`commission ${rupees(e.commissionInr)} + platform fees ${rupees(e.platformFeesInr)}`} />
      </div>
      <div className="space-y-1">
        <Row label={`Delivery cost alone (${e.soloTrips} × ${rupees(e.soloTripCostInr)})`} value={rupees(e.soloDeliveryCostInr)} />
        <Row label="Pooled delivery fees collected" value={rupees(e.feesCollectedInr)} />
        <Row label="Rider payout" value={`− ${rupees(e.riderPayInr)}`} />
        {e.runnerRewardInr > 0 && <Row label="Floor runner reward" value={`− ${rupees(e.runnerRewardInr)}`} />}
        {e.creditsInr > 0 && <Row label="Late credits" value={`− ${rupees(e.creditsInr)}`} />}
        <Row bold label="Delivery fees minus delivery costs" value={rupees(e.deliveryMarginInr)} />
      </div>
      <p className="text-[11px] text-slate-500">
        {e.label}. {e.swiggyEarnsNote}
      </p>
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
  const confirmed = payments.filter((p) => p.status === 'HOST_CONFIRMED').length;
  return (
    <Card
      title={`Split pay · ${confirmed}/${payments.length} confirmed`}
      aside={<Badge tone="dark">Dry run: order not placed</Badge>}
    >
      <p className="rounded-xl bg-amber-50 px-3 py-2 text-xs text-amber-950">
        Payment is confirmed by the host, not verified automatically.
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
              <a href={p.upiDeepLink} className="block font-semibold text-slate-600 underline">
                Open in UPI app
              </a>
              {p.status === 'PENDING' && (
                <Button small disabled={busy} onClick={() => run(() => api.huddleUpdatePayment(p.id, 'MARKED_PAID'))}>
                  I paid
                </Button>
              )}
              {p.status === 'MARKED_PAID' && (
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

export function CollectCard({ entry, persona, run, busy }) {
  const { pool, runner, lines, credits, times } = entry;
  if (!['ORDERED', 'DISPATCHED', 'DELIVERED', 'CREDITED'].includes(pool.status)) return null;

  const bags = {};
  lines
    .filter((l) => !l.simulated)
    .forEach((l) => {
      bags[l.memberName] = bags[l.memberName] || [];
      bags[l.memberName].push(`${l.quantity}× ${l.itemName}`);
    });
  const arrived = Boolean(times.arrived);
  const collected = pool.runnerStatus === 'COLLECTED';
  const inWindow = lines.some((l) => !l.simulated && l.memberId === persona.id);
  const act = (action) =>
    run(() =>
      api.huddleRunner(pool.id, {
        memberId: runner?.memberId || persona.id,
        runnerName: runner?.runnerName || persona.name,
        action,
      })
    );

  return (
    <Card title="Collect at the gate" aside={runner && <Badge tone="green">{runner.rewardLabel}</Badge>}>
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
        {!runner && (
          <Button disabled={busy || !inWindow} onClick={() => act('ASSIGNED')}>
            {inWindow ? `${persona.name} volunteers to collect` : `${persona.name} has no order here`}
          </Button>
        )}
        {runner && !collected && (
          <Button variant="primary" disabled={busy || !arrived} onClick={() => act('COLLECTED')}>
            {runner.runnerName}: mark collected
          </Button>
        )}
      </div>

      {arrived && (
        <p className="text-sm text-slate-700">
          Arrived <strong>{times.arrived}</strong>
          {pool.status === 'CREDITED' ? `, after the ${times.end} window end.` : '.'}
          {collected && ` ${runner.runnerName} has collected every bag.`}
        </p>
      )}
      {credits.length > 0 && (
        <p className="rounded-xl bg-rose-50 px-3 py-2 text-sm font-semibold text-rose-800">
          Late credit (proposed): {credits.map((c) => `${c.memberName} ${rupees(c.amountInr)}`).join(', ')}
        </p>
      )}

      <div>
        <div className="mb-1 text-xs font-semibold text-slate-600">Runner checklist</div>
        <ul className="space-y-1 text-sm">
          {Object.entries(bags).map(([name, items]) => (
            <li key={name} className="flex items-start gap-2">
              <input key={String(collected)} type="checkbox" className="mt-1" aria-label={`Bag for ${name}`} defaultChecked={collected} disabled={collected} />
              <span>
                <strong>{name}</strong>: {items.join(', ')}
              </span>
            </li>
          ))}
        </ul>
      </div>
      <SimulatedNote>Rider movement and arrival time are driven by the buttons above.</SimulatedNote>
    </Card>
  );
}
