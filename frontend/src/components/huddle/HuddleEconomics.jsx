import React, { useEffect, useState } from 'react';
import { api } from '../../services/api';
import { Badge, Card, rupees } from './ui';
import { Money } from './AfterCutoff';

export default function HuddleEconomics() {
  const [members, setMembers] = useState(8);
  const [restaurants, setRestaurants] = useState(2);
  const [secondMembers, setSecondMembers] = useState(2);
  const [data, setData] = useState(null);
  const [problem, setProblem] = useState('');

  useEffect(() => {
    api
      .huddleEconomics(members, restaurants, secondMembers)
      .then((res) => {
        setData(res);
        setProblem('');
      })
      .catch((e) => setProblem(e.message));
  }, [members, restaurants, secondMembers]);

  return (
    <Card title="One delivery window" aside={<Badge tone="amber">Our assumptions, not Swiggy figures</Badge>}>
      <div className="flex flex-wrap items-center gap-6 text-sm">
        <label className="flex items-center gap-3">
          Students: <strong>{members}</strong>
          <input type="range" min="2" max="20" value={members} onChange={(e) => setMembers(Number(e.target.value))} className="accent-[#FC8019]" />
        </label>
        <label className="flex items-center gap-2">
          Restaurants
          <select value={restaurants} onChange={(e) => setRestaurants(Number(e.target.value))} className="rounded-lg border border-slate-300 px-2 py-1">
            <option value={1}>1</option>
            <option value={2}>2</option>
          </select>
        </label>
        {restaurants === 2 && (
          <label className="flex items-center gap-2">
            Students at the second
            <input
              type="number"
              min="2"
              max={members}
              value={secondMembers}
              onChange={(ev) => setSecondMembers(Number(ev.target.value) || 2)}
              className="w-16 rounded-lg border border-slate-300 px-2 py-1"
            />
          </label>
        )}
      </div>
      {problem && <p className="text-sm text-rose-700">{problem}</p>}
      {data && !data.pooled && (
        <p className="text-sm text-amber-900">Under {data.minPoolSize} students the window falls back to normal delivery.</p>
      )}
      {data && data.pooled && (
        <>
          <div className="flex flex-wrap gap-2 text-sm">
            {[...new Set(data.memberPrices.map((m) => m.feeInr))].map((fee) => (
              <span key={fee} className="rounded-xl border border-orange-200 bg-orange-50 px-3 py-2">
                {data.memberPrices.filter((m) => m.feeInr === fee).length} students pay <strong>{rupees(fee)}</strong> delivery
              </span>
            ))}
          </div>
          <p className="text-xs text-slate-500">Assumes {rupees(data.orderValueInr)} of food per student.</p>
          <Money economics={data} />
        </>
      )}
      <p className="text-xs text-slate-500">
        The pooled rider earns more per run than for one solo trip, but riders as a group are paid less because there are fewer
        trips. That trade-off needs rider consultation and a real pilot before anyone relies on it.
      </p>
    </Card>
  );
}
