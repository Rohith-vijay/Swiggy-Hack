import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowRight } from 'lucide-react';
import { api } from '../services/api';
import { Badge, Button, Card } from '../components/huddle/ui';

const STEPS = [
  ['Mess signal', 'Two students grumble about tonight’s mess dinner in the group chat. A 9:00–9:15 PM window opens at Gate 2.'],
  ['Order', 'Friends type “get me a chicken biryani no raita” or “same pizza for me”, or pick from a menu. A second restaurant joins the delivery once two people order from it.'],
  ['Fee falls', 'More people means a lower delivery fee, down to a floor. If joining would not save you money, it says so.'],
  ['Cutoff', 'At 8:20 PM the optimiser plans rider runs and tells each kitchen when to start cooking.'],
  ['Pay', 'The host confirms (dry run). Each person gets a UPI QR for their own share.'],
  ['Collect', 'Each student collects their own bag with a private 4-digit secret code (or entrusts a friend). 1-min grace after arrival, then ₹2/min late-pickup fee.'],
];

const BORROWED = [
  ['Meituan Pinhaofan (China)', 'Pooled orders at a visibly lower price: 35M+ daily orders reported (KrASIA, Jul 2025); a share of about 10% was reported for a different period.'],
  ['What went wrong there', 'Lower rider pay, no delivery deadline, merchant price wars. So we set per-run rider pay, a promised window and no forced price cuts.'],
  ['Foodsby (US)', 'Scheduled delivery to one building with an order cutoff and a central pickup.'],
  ['DoorDash DoubleDash (US)', 'Adding a nearby store without a second delivery fee.'],
  ['Ritual Piggyback (US, Canada)', 'One colleague picks up for the group.'],
  ['Grab (Southeast Asia)', 'Split payment in group orders.'],
];

export default function LandingPage() {
  const navigate = useNavigate();
  const [problem, setProblem] = useState('');
  const [starting, setStarting] = useState(false);

  const start = async () => {
    setStarting(true);
    setProblem('');
    try {
      await api.huddleReset();
      navigate('/chat');
    } catch (e) {
      setProblem(`Can't reach the backend: ${e.message}`);
      setStarting(false);
    }
  };

  return (
    <div className="mx-auto max-w-5xl space-y-6 px-4 py-10">
      <section className="space-y-4">
        <Badge tone="orange">Swiggy Food for Thought 2.0 · student team prototype</Badge>
        <h1 className="font-display text-4xl font-extrabold tracking-tight text-slate-900 md:text-5xl">
          Order together. Pay less for delivery.
        </h1>
        <p className="max-w-2xl text-lg text-slate-600">
          Hostel students join a shared delivery window to one gate: one rider, one stop, and each person pays only their own share.
        </p>
        <div className="flex flex-wrap gap-3">
          <Button variant="primary" disabled={starting} onClick={start}>
            {starting ? 'Resetting…' : 'Start a fresh demo'} <ArrowRight className="h-4 w-4" />
          </Button>
          <Link to="/ops" className="rounded-xl border border-slate-300 bg-white px-4 py-2.5 text-sm font-semibold text-slate-800 hover:bg-slate-50">
            Ops view
          </Link>
          <Link to="/business" className="rounded-xl border border-slate-300 bg-white px-4 py-2.5 text-sm font-semibold text-slate-800 hover:bg-slate-50">
            Economics
          </Link>
        </div>
        {problem && <p className="text-sm font-semibold text-rose-700">{problem}</p>}
      </section>

      <ol className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {STEPS.map(([title, body], i) => (
          <li key={title} className="rounded-2xl border border-slate-200 bg-white p-4">
            <div className="font-display text-sm font-bold text-[#FC8019]">
              {i + 1}. {title}
            </div>
            <p className="mt-1 text-sm text-slate-600">{body}</p>
          </li>
        ))}
      </ol>

      <div className="grid gap-4 md:grid-cols-2">
        <Card title="From Swiggy Food MCP" aside={<Badge tone="green">when connected</Badge>}>
          <p className="text-sm text-slate-600">
            Your saved addresses, restaurants that can reach the window, their menus, and the real cart price including delivery
            charge. Without a connected account every window is labelled “Sample data”.
          </p>
        </Card>
        <Card title="Simulated in this prototype" aside={<Badge tone="amber">needs Swiggy</Badge>}>
          <p className="text-sm text-slate-600">
            Pooling several people into one rider run, rider movement and arrival, late credits, secret-code gate handovers,
            ₹2/min late-pickup fees, the mess menu and all fee and rider-pay amounts. UPI payments are confirmed by the host. Orders are never placed.
          </p>
        </Card>
      </div>

      <Card title="Ideas we borrowed">
        <dl className="space-y-2 text-sm">
          {BORROWED.map(([name, text]) => (
            <div key={name} className="grid gap-1 sm:grid-cols-[220px_1fr]">
              <dt className="font-semibold text-slate-900">{name}</dt>
              <dd className="text-slate-600">{text}</dd>
            </div>
          ))}
        </dl>
        <p className="text-xs text-slate-500">
          Swiggy already offers scheduled delivery, rider batching and group ordering. What this adds is a shared drop point with
          a fee that falls as people join, split pay, and secret-code gate pickup with optional trusted delegation.
        </p>
      </Card>
    </div>
  );
}
