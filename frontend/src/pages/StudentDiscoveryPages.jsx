import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  MapPin,
  Search,
  Star,
  Clock,
  ShoppingBag,
  ChevronRight,
  Plus,
  Minus,
  ShieldAlert,
  Bell,
  ArrowLeft,
  Sparkles,
} from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';
import { useLivePolling } from '../hooks/useLivePolling';
import StudentMobileLayout from '../layouts/StudentMobileLayout';

export function StudentHomePage() {
  const { activeStudent, restrictions, notifications } = useApp();
  const [orders, setOrders] = useState([]);
  const [restaurants, setRestaurants] = useState([]);

  const refreshHome = React.useCallback(() => {
    api.getOrders(activeStudent.id).then(setOrders).catch(() => {});
  }, [activeStudent.id]);

  useEffect(() => {
    api.getRestaurants().then(setRestaurants).catch(() => {});
  }, []);

  useLivePolling(refreshHome, 2200, true);

  const studentNotifs = notifications.filter((n) => n.studentId === activeStudent.id);

  return (
    <StudentMobileLayout title={`Hi, ${activeStudent.name}`} subtitle="KL University Campus Dining">
      {/* Gate Windows Banner */}
      <div className="rounded-2xl bg-gradient-to-br from-slate-900 to-orange-950 p-4 text-white space-y-2 shadow-md">
        <div className="flex items-center justify-between">
          <span className="rounded-full bg-[#FC8019] px-2.5 py-0.5 text-[10px] font-bold uppercase">
            Gate Windows Active
          </span>
          <span className="text-[11px] text-emerald-300 font-semibold">Save up to ₹4/order</span>
        </div>
        <h2 className="font-display text-base font-bold">Deliver to your Campus Gate on your schedule</h2>
        <p className="text-xs text-slate-300">
          Pick a 15-min arrival slot at KL Main Gate or Hostel Gate — zero waiting outside in the dark.
        </p>
        <Link
          to="/student/restaurants"
          className="mt-1 inline-flex items-center gap-1.5 rounded-xl bg-white px-3.5 py-2 text-xs font-bold text-slate-900 hover:bg-orange-50 transition"
        >
          <span>Explore Restaurants</span>
          <ChevronRight className="h-3.5 w-3.5" />
        </Link>
      </div>

      {/* Campus Curfew / Restriction Notice */}
      {restrictions.length > 0 && (
        <div className="rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900 flex items-start gap-2">
          <ShieldAlert className="h-4 w-4 text-amber-600 shrink-0 mt-0.5" />
          <div>
            <div className="font-bold">Campus Gate Policy</div>
            <p className="text-[11px]">{restrictions[0].description}</p>
          </div>
        </div>
      )}

      {/* Latest Gate Notification */}
      {studentNotifs.length > 0 && (
        <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 space-y-1">
          <div className="flex items-center gap-1.5 text-xs font-bold text-emerald-800">
            <Bell className="h-3.5 w-3.5" />
            <span>{studentNotifs[0].title}</span>
          </div>
          <p className="text-[11px] text-emerald-900">{studentNotifs[0].message}</p>
        </div>
      )}

      {/* Active Orders */}
      <div className="space-y-2">
        <div className="flex items-center justify-between">
          <h3 className="font-display text-xs font-bold uppercase tracking-wider text-slate-500">
            Your Recent Orders ({orders.length})
          </h3>
          <Link to="/student/orders" className="text-xs font-bold text-[#FC8019]">View all</Link>
        </div>
        {orders.length === 0 ? (
          <div className="rounded-xl border border-dashed border-slate-300 bg-white p-4 text-center text-xs text-slate-500">
            No orders yet for {activeStudent.name}. Tap Explore Restaurants to place one!
          </div>
        ) : (
          orders.slice(0, 2).map((o) => (
            <Link
              key={o.id}
              to={`/student/orders/${o.id}`}
              className="block rounded-xl border border-slate-200 bg-white p-3 hover:border-[#FC8019] transition"
            >
              <div className="flex items-center justify-between">
                <span className="font-bold text-xs text-slate-900">{o.restaurantName}</span>
                <span className="rounded-full bg-orange-50 px-2 py-0.5 text-[10px] font-bold text-orange-700">
                  {o.status}
                </span>
              </div>
              <div className="mt-1 flex items-center justify-between text-[11px] text-slate-500">
                <span>{o.gateName} • {o.windowLabel || 'ASAP'}</span>
                <span className="font-semibold text-slate-800">₹{o.totalPayableInr}</span>
              </div>
            </Link>
          ))
        )}
      </div>

      {/* Quick Restaurants */}
      <div className="space-y-2">
        <h3 className="font-display text-xs font-bold uppercase tracking-wider text-slate-500">
          Popular Near KL University
        </h3>
        <div className="space-y-2">
          {restaurants.slice(0, 4).map((r) => (
            <Link
              key={r.id}
              to={`/student/restaurants/${r.id}`}
              className="flex items-center justify-between rounded-xl border border-slate-200 bg-white p-3 hover:border-[#FC8019] transition"
            >
              <div>
                <div className="text-xs font-bold text-slate-900">{r.name}</div>
                <div className="text-[11px] text-slate-500">{r.cuisineSummary}</div>
                <div className="mt-1 flex items-center gap-2 text-[11px] text-slate-600">
                  <span className="flex items-center gap-0.5 font-semibold text-emerald-700">
                    <Star className="h-3 w-3 fill-emerald-600 text-emerald-600" /> {r.rating}
                  </span>
                  <span>• Prep {r.avgPrepMinutes}m</span>
                  <span>• {r.areaName}</span>
                </div>
              </div>
              <ChevronRight className="h-4 w-4 text-slate-400" />
            </Link>
          ))}
        </div>
      </div>
    </StudentMobileLayout>
  );
}

export function RestaurantDiscoveryPage() {
  const [query, setQuery] = useState('');
  const [results, setResults] = useState([]);
  const [meta, setMeta] = useState({ dataSource: 'SIMULATED_DEMO', fallbackReason: '' });
  const [loading, setLoading] = useState(true);

  const runSearch = async (q) => {
    setLoading(true);
    try {
      const res = await api.mcpSearchRestaurants(q);
      setResults(res.restaurants || []);
      setMeta({ dataSource: res.dataSource, fallbackReason: res.fallbackReason || '' });
    } catch (e) {
      console.error(e);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    runSearch('');
  }, []);

  return (
    <StudentMobileLayout title="Discover Restaurants" subtitle="Swiggy MCP + KL Demo Catalog" backTo="/student">
      <form
        onSubmit={(e) => {
          e.preventDefault();
          runSearch(query);
        }}
        className="flex gap-2"
      >
        <div className="relative flex-1">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            id="restaurant-search-input"
            name="restaurantSearch"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search biryani, pizza, noodles..."
            className="w-full rounded-xl border border-slate-200 bg-white pl-9 pr-3 py-2 text-xs focus:border-[#FC8019] focus:outline-none"
          />
        </div>
        <button type="submit" className="rounded-xl bg-slate-900 px-3 py-2 text-xs font-bold text-white cursor-pointer">
          Go
        </button>
      </form>

      <div className={`rounded-xl px-3 py-2 text-[11px] border ${
        meta.dataSource === 'SWIGGY_MCP_LIVE'
          ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
          : 'bg-amber-50 border-amber-200 text-amber-800'
      }`}>
        <strong>Source: {meta.dataSource}</strong>
        {meta.fallbackReason && <div className="mt-0.5 opacity-90">{meta.fallbackReason}</div>}
      </div>

      {loading ? (
        <div className="py-12 text-center text-xs text-slate-500">Searching restaurants...</div>
      ) : (
        <div className="space-y-2.5">
          {results.map((r) => (
            <Link
              key={r.id}
              to={`/student/restaurants/${r.id}`}
              className="block rounded-2xl border border-slate-200 bg-white p-3.5 shadow-xs hover:border-[#FC8019] transition"
            >
              <div className="flex items-start justify-between gap-2">
                <div>
                  <h3 className="font-display text-sm font-bold text-slate-900">{r.name}</h3>
                  <p className="text-[11px] text-slate-500">{Array.isArray(r.cuisines) ? r.cuisines.join(', ') : r.cuisineSummary}</p>
                </div>
                <span className="rounded-lg bg-emerald-600 px-1.5 py-0.5 text-[11px] font-bold text-white">
                  ★ {r.avgRating || r.rating || 4.3}
                </span>
              </div>
              <div className="mt-2 flex flex-wrap items-center gap-2 text-[11px] text-slate-600">
                <span className="inline-flex items-center gap-1 rounded-md bg-slate-100 px-2 py-0.5">
                  <Clock className="h-3 w-3 text-[#FC8019]" /> Prep ~{r.avgPrepMinutes || r.deliveryTimeMinutes || 15}m
                </span>
                <span>{r.areaName}</span>
                {r.corridorTag && (
                  <span className="rounded-md bg-orange-50 px-2 py-0.5 text-orange-700 font-semibold">
                    {r.corridorTag}
                  </span>
                )}
              </div>
            </Link>
          ))}
        </div>
      )}
    </StudentMobileLayout>
  );
}

export function RestaurantMenuPage() {
  const { id } = useParams();
  const { cart, addToCart, updateCartQty } = useApp();
  const [restaurant, setRestaurant] = useState(null);
  const [items, setItems] = useState([]);
  const [source, setSource] = useState('SIMULATED_DEMO');

  useEffect(() => {
    api.mcpRestaurantMenu(id).then((res) => {
      setRestaurant(res.restaurant);
      setSource(res.dataSource || 'SIMULATED_DEMO');
      if (res.items) {
        setItems(res.items);
      } else if (res.categories) {
        setItems(res.categories.flatMap((c) => c.items || []));
      }
    });
  }, [id]);

  const getQty = (itemId) => cart.items.find((i) => i.menuItemId === itemId)?.quantity || 0;

  return (
    <StudentMobileLayout
      title={restaurant?.name || 'Menu'}
      subtitle={restaurant ? `${restaurant.areaName || ''} • Prep ~${restaurant.avgPrepMinutes || 15}m` : 'Loading...'}
      backTo="/student/restaurants"
    >
      <div className="rounded-xl bg-slate-900 px-3 py-2 text-[11px] text-slate-200 flex items-center justify-between">
        <span>Data Source: <strong>{source}</strong></span>
        <span className="text-orange-300 font-semibold">Gate Windows Eligible</span>
      </div>

      <div className="space-y-3">
        {items.map((item) => {
          const qty = getQty(item.id);
          const price = item.priceInr || item.price || 199;
          const isVeg = item.veg ?? item.isVeg ?? true;
          return (
            <div key={item.id} className="rounded-2xl border border-slate-200 bg-white p-3.5 flex items-center justify-between gap-3">
              <div className="space-y-1 flex-1">
                <div className="flex items-center gap-1.5">
                  <span className={`inline-block h-3 w-3 rounded-xs border-2 ${isVeg ? 'border-emerald-600' : 'border-red-600'}`} />
                  {item.bestseller && (
                    <span className="text-[10px] font-bold uppercase text-[#FC8019]">Bestseller</span>
                  )}
                </div>
                <div className="text-xs font-bold text-slate-900">{item.name}</div>
                <div className="text-xs font-extrabold text-slate-800">₹{price}</div>
                {item.description && <p className="text-[11px] text-slate-500 line-clamp-2">{item.description}</p>}
              </div>

              <div>
                {qty === 0 ? (
                  <button
                    onClick={() => addToCart(restaurant, item)}
                    className="rounded-xl border border-orange-300 bg-orange-50 px-4 py-1.5 text-xs font-bold text-[#FC8019] hover:bg-[#FC8019] hover:text-white transition cursor-pointer"
                  >
                    ADD
                  </button>
                ) : (
                  <div className="flex items-center gap-2 rounded-xl bg-[#FC8019] px-2 py-1 text-white">
                    <button onClick={() => updateCartQty(item.id, -1)} className="p-0.5 cursor-pointer"><Minus className="h-3.5 w-3.5" /></button>
                    <span className="text-xs font-bold">{qty}</span>
                    <button onClick={() => updateCartQty(item.id, 1)} className="p-0.5 cursor-pointer"><Plus className="h-3.5 w-3.5" /></button>
                  </div>
                )}
              </div>
            </div>
          );
        })}
      </div>
    </StudentMobileLayout>
  );
}
