import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  MapPin,
  Search,
  Star,
  Clock,
  ChevronRight,
  Plus,
  Minus,
  ShieldAlert,
  Bell,
  Sparkles,
  Utensils,
  Users,
} from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';
import { useLivePolling } from '../hooks/useLivePolling';
import StudentMobileLayout from '../layouts/StudentMobileLayout';

const CATEGORIES = ['All', 'Biryani', 'Pizza', 'Noodles', 'Burgers', 'Tiffins', 'Rolls', 'Momos', 'Desserts'];

export function StudentHomePage() {
  const { activeStudent, restrictions, notifications } = useApp();
  const [orders, setOrders] = useState([]);
  const [restaurants, setRestaurants] = useState([]);
  const [loading, setLoading] = useState(true);
  const [selectedCategory, setSelectedCategory] = useState('All');

  const refreshHome = React.useCallback(async () => {
    try {
      const oRes = await api.getOrders(activeStudent.id);
      setOrders(oRes || []);
    } catch {
      // keep last known orders
    }
  }, [activeStudent.id]);

  useEffect(() => {
    setLoading(true);
    Promise.all([api.getOrders(activeStudent.id), api.getRestaurants()])
      .then(([oRes, rRes]) => {
        setOrders(oRes || []);
        setRestaurants(rRes || []);
      })
      .catch(() => {})
      .finally(() => setLoading(false));
  }, [activeStudent.id]);

  useLivePolling(refreshHome, 2500, true);

  const studentNotifs = notifications.filter((n) => n.studentId === activeStudent.id);
  const filteredRestaurants = restaurants.filter((r) => {
    if (selectedCategory === 'All') return true;
    const haystack = `${r.name} ${r.cuisineSummary || ''}`.toLowerCase();
    return haystack.includes(selectedCategory.toLowerCase());
  });

  return (
    <StudentMobileLayout title={`Hi, ${activeStudent.name}`} subtitle="Gate-Permitted Campus Dining">
      {/* Prominent Gate Windows Entry Card */}
      <div className="rounded-2xl bg-gradient-to-br from-slate-900 to-orange-950 p-4 text-white space-y-2 shadow-md">
        <div className="flex items-center justify-between">
          <span className="inline-flex items-center gap-1 rounded-full bg-[#FC8019] px-2.5 py-0.5 text-[10px] font-bold uppercase">
            <Sparkles className="h-3 w-3" /> Flexible Delivery Windows
          </span>
          <span className="text-[11px] text-emerald-300 font-semibold">On-Slot Promise</span>
        </div>
        <h2 className="font-display text-base font-bold leading-snug">
          Pick your 15-min gate arrival window
        </h2>
        <p className="text-xs text-slate-300">
          Choose a convenient delivery slot before hostel curfews. Compatible independent orders may coordinate to save trips and cut gate waiting.
        </p>
        <div className="flex flex-wrap gap-2 pt-1">
          <Link
            to="/student/restaurants"
            className="inline-flex items-center gap-1.5 rounded-xl bg-white px-3.5 py-2 text-xs font-bold text-slate-900 hover:bg-orange-50 transition"
          >
            <span>Browse Restaurants</span>
            <ChevronRight className="h-3.5 w-3.5" />
          </Link>
          <Link
            to="/student/window"
            className="inline-flex items-center gap-1 rounded-xl bg-white/15 px-3 py-2 text-xs font-semibold text-white hover:bg-white/25 transition"
          >
            <Clock className="h-3.5 w-3.5" />
            <span>Check Live Slots</span>
          </Link>
          <Link
            to="/student/gate-windows"
            className="inline-flex items-center gap-1 rounded-xl bg-[#FC8019] px-3 py-2 text-xs font-bold text-white hover:bg-orange-600 transition"
          >
            <Users className="h-3.5 w-3.5" />
            <span>Join Existing Gate Window</span>
          </Link>
          <Link
            to="/student/gate-windows?mode=create"
            className="inline-flex items-center gap-1 rounded-xl bg-white/15 px-3 py-2 text-xs font-semibold text-white hover:bg-white/25 transition"
          >
            <Plus className="h-3.5 w-3.5" />
            <span>Create New Gate Window</span>
          </Link>
        </div>
      </div>

      {/* Category Chips */}
      <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
        {CATEGORIES.map((cat) => (
          <button
            key={cat}
            onClick={() => setSelectedCategory(cat)}
            className={`shrink-0 rounded-full px-3 py-1 text-[11px] font-bold border transition cursor-pointer ${
              selectedCategory === cat
                ? 'bg-[#FC8019] text-white border-[#FC8019]'
                : 'bg-white text-slate-600 border-slate-200 hover:border-slate-300'
            }`}
          >
            {cat}
          </button>
        ))}
      </div>

      {/* Campus Curfew / Policy Notice */}
      {restrictions.length > 0 && (
        <div className="rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900 flex items-start gap-2">
          <ShieldAlert className="h-4 w-4 text-amber-600 shrink-0 mt-0.5" />
          <div>
            <div className="font-bold">Campus Delivery Boundary</div>
            <p className="text-[11px] leading-snug">{restrictions[0].description}</p>
          </div>
        </div>
      )}

      {/* Latest Gate Notification */}
      {studentNotifs.length > 0 && (
        <Link
          to="/student/orders"
          className="block rounded-xl border border-emerald-200 bg-emerald-50 p-3 space-y-1 hover:border-emerald-400 transition"
        >
          <div className="flex items-center gap-1.5 text-xs font-bold text-emerald-800">
            <Bell className="h-3.5 w-3.5" />
            <span>{studentNotifs[0].title}</span>
          </div>
          <p className="text-[11px] text-emerald-900">{studentNotifs[0].message}</p>
        </Link>
      )}

      {/* Active Orders */}
      <div className="space-y-2">
        <div className="flex items-center justify-between">
          <h3 className="font-display text-xs font-bold uppercase tracking-wider text-slate-500">
            {activeStudent.name}&apos;s Recent Orders ({orders.length})
          </h3>
          <Link to="/student/orders" className="text-xs font-bold text-[#FC8019] hover:underline">
            Track All
          </Link>
        </div>

        {loading ? (
          <div className="rounded-xl border border-slate-200 bg-white p-4 text-center text-xs text-slate-400">
            Loading orders...
          </div>
        ) : orders.length === 0 ? (
          <div className="rounded-xl border border-dashed border-slate-300 bg-white p-4 text-center text-xs text-slate-500">
            No orders yet for {activeStudent.name}. Pick a dish below!
          </div>
        ) : (
          orders.slice(0, 3).map((o) => (
            <Link
              key={o.id}
              to={`/student/orders/${o.id}`}
              className="block rounded-xl border border-slate-200 bg-white p-3 shadow-xs hover:border-[#FC8019] transition"
            >
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold text-slate-900">{o.restaurantName}</span>
                <span className="rounded-full bg-orange-50 px-2 py-0.5 text-[10px] font-bold text-orange-700">
                  {o.status}
                </span>
              </div>
              <div className="mt-1 flex items-center justify-between text-[11px] text-slate-500">
                <span>
                  {o.gateName} • {o.windowLabel || 'ASAP'}
                </span>
                <span className="font-semibold text-slate-800">₹{o.totalPayableInr}</span>
              </div>
            </Link>
          ))
        )}
      </div>

      {/* Restaurants List */}
      <div className="space-y-2">
        <div className="flex items-center justify-between">
          <h3 className="font-display text-xs font-bold uppercase tracking-wider text-slate-500">
            {selectedCategory === 'All' ? 'Nearby Restaurants' : `${selectedCategory} Spots`}
          </h3>
          <Link to="/student/restaurants" className="text-xs font-bold text-[#FC8019]">
            See All
          </Link>
        </div>
        <div className="space-y-2">
          {filteredRestaurants.slice(0, 5).map((r) => (
            <Link
              key={r.id}
              to={`/student/restaurants/${r.id}`}
              className="flex items-center justify-between rounded-xl border border-slate-200 bg-white p-3 hover:border-[#FC8019] transition"
            >
              <div className="space-y-1">
                <div className="flex items-center gap-1.5">
                  <span className="text-xs font-bold text-slate-900">{r.name}</span>
                </div>
                <div className="text-[11px] text-slate-500">{r.cuisineSummary}</div>
                <div className="flex flex-wrap items-center gap-2 text-[10px] text-slate-600">
                  <span className="flex items-center gap-0.5 font-bold text-emerald-700">
                    <Star className="h-3 w-3 fill-emerald-600 text-emerald-600" /> {r.rating}
                  </span>
                  <span>• Prep {r.avgPrepMinutes}m</span>
                  <span className="rounded bg-emerald-50 px-1.5 py-0.5 font-semibold text-emerald-700">
                    Window Eligible
                  </span>
                </div>
              </div>
              <ChevronRight className="h-4 w-4 text-slate-400 shrink-0" />
            </Link>
          ))}
        </div>
      </div>
    </StudentMobileLayout>
  );
}

export function RestaurantDiscoveryPage() {
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState('All');
  const [results, setResults] = useState([]);
  const [meta, setMeta] = useState({ dataSource: 'SIMULATED_DEMO', fallbackReason: '' });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const runSearch = async (q) => {
    setLoading(true);
    setError('');
    try {
      const res = await api.mcpSearchRestaurants(q);
      setResults(res.restaurants || []);
      setMeta({ dataSource: res.dataSource, fallbackReason: res.fallbackReason || '' });
    } catch (e) {
      setError(e.message || 'Could not load restaurants');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    runSearch('');
  }, []);

  const visible = results.filter((r) => {
    if (category === 'All') return true;
    const text = `${r.name || ''} ${Array.isArray(r.cuisines) ? r.cuisines.join(' ') : r.cuisineSummary || ''}`.toLowerCase();
    return text.includes(category.toLowerCase());
  });

  return (
    <StudentMobileLayout title="Discover Restaurants" subtitle="Swiggy MCP + Corridor Catalog" backTo="/student">
      <form
        onSubmit={(e) => {
          e.preventDefault();
          runSearch(query);
        }}
        className="flex gap-2"
      >
        <div className="relative flex-1">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <label htmlFor="restaurant-search-input" className="sr-only">
            Search restaurants or dishes
          </label>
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

      <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
        {CATEGORIES.map((c) => (
          <button
            key={c}
            onClick={() => setCategory(c)}
            className={`shrink-0 rounded-full px-2.5 py-1 text-[10px] font-bold border cursor-pointer ${
              category === c ? 'bg-slate-900 text-white border-slate-900' : 'bg-white text-slate-600 border-slate-200'
            }`}
          >
            {c}
          </button>
        ))}
      </div>

      <div
        className={`rounded-xl px-3 py-2 text-[11px] border ${
          meta.dataSource === 'SWIGGY_MCP_LIVE'
            ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
            : 'bg-amber-50 border-amber-200 text-amber-800'
        }`}
      >
        <strong>Source: {meta.dataSource}</strong>
        {meta.fallbackReason && <div className="mt-0.5 opacity-90">{meta.fallbackReason}</div>}
      </div>

      {error && (
        <div className="rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700 font-semibold">{error}</div>
      )}

      {loading ? (
        <div className="py-12 text-center text-xs text-slate-500">Searching restaurants...</div>
      ) : visible.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-xs text-slate-500">
          No matching restaurants found. Try clearing your filter.
        </div>
      ) : (
        <div className="space-y-2.5">
          {visible.map((r) => (
            <Link
              key={r.id}
              to={`/student/restaurants/${r.id}`}
              className="block rounded-2xl border border-slate-200 bg-white p-3.5 shadow-xs hover:border-[#FC8019] transition"
            >
              <div className="flex items-start justify-between gap-2">
                <div>
                  <h3 className="font-display text-sm font-bold text-slate-900">{r.name}</h3>
                  <p className="text-[11px] text-slate-500">
                    {Array.isArray(r.cuisines) ? r.cuisines.join(', ') : r.cuisineSummary}
                  </p>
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
                <span className="rounded-md bg-emerald-50 px-2 py-0.5 text-emerald-800 font-semibold">
                  Gate Window Eligible
                </span>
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
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    setLoading(true);
    setError('');
    api
      .mcpRestaurantMenu(id)
      .then((res) => {
        setRestaurant(res.restaurant);
        setSource(res.dataSource || 'SIMULATED_DEMO');
        if (res.items) {
          setItems(res.items);
        } else if (res.categories) {
          setItems(res.categories.flatMap((c) => c.items || []));
        }
      })
      .catch((e) => setError(e.message || 'Could not load menu'))
      .finally(() => setLoading(false));
  }, [id]);

  const getQty = (itemId) => cart.items.find((i) => i.menuItemId === itemId)?.quantity || 0;

  return (
    <StudentMobileLayout
      title={restaurant?.name || 'Menu'}
      subtitle={restaurant ? `${restaurant.areaName || ''} • Prep ~${restaurant.avgPrepMinutes || 15}m` : 'Loading...'}
      backTo="/student/restaurants"
    >
      <div className="rounded-xl bg-slate-900 px-3 py-2 text-[11px] text-slate-200 flex items-center justify-between">
        <span>
          Source: <strong>{source}</strong>
        </span>
        <span className="text-orange-300 font-semibold">Prep ~{restaurant?.avgPrepMinutes || 15}m • Window Ready</span>
      </div>

      {error && (
        <div className="rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700 font-semibold">{error}</div>
      )}

      {loading ? (
        <div className="py-12 text-center text-xs text-slate-500">Loading menu items...</div>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-xs text-slate-500">
          No items available for this restaurant.
        </div>
      ) : (
        <div className="space-y-3">
          {items.map((item) => {
            const qty = getQty(item.id);
            const price = item.priceInr || item.price || 199;
            const isVeg = item.veg ?? item.isVeg ?? true;
            return (
              <div key={item.id} className="rounded-2xl border border-slate-200 bg-white p-3.5 flex items-center justify-between gap-3">
                <div className="space-y-1 flex-1">
                  <div className="flex items-center gap-1.5">
                    <span
                      className={`inline-block h-3 w-3 rounded-xs border-2 ${
                        isVeg ? 'border-emerald-600' : 'border-red-600'
                      }`}
                    />
                    {item.bestseller && (
                      <span className="text-[10px] font-bold uppercase text-[#FC8019]">Bestseller</span>
                    )}
                    <span className="inline-flex items-center gap-0.5 text-[10px] text-slate-400">
                      <Utensils className="h-2.5 w-2.5" /> {item.category || 'Fresh'}
                    </span>
                  </div>
                  <div className="text-xs font-bold text-slate-900">{item.name}</div>
                  <div className="text-xs font-extrabold text-slate-800">₹{price}</div>
                  {item.description && <p className="text-[11px] text-slate-500 line-clamp-2">{item.description}</p>}
                </div>

                <div>
                  {qty === 0 ? (
                    <button
                      onClick={() => addToCart(restaurant, item)}
                      aria-label={`Add ${item.name}`}
                      className="rounded-xl border border-orange-300 bg-orange-50 px-4 py-1.5 text-xs font-bold text-[#FC8019] hover:bg-[#FC8019] hover:text-white transition cursor-pointer"
                    >
                      ADD
                    </button>
                  ) : (
                    <div className="flex items-center gap-2 rounded-xl bg-[#FC8019] px-2 py-1 text-white">
                      <button
                        onClick={() => updateCartQty(item.id, -1)}
                        aria-label={`Decrease quantity of ${item.name}`}
                        className="p-0.5 cursor-pointer"
                      >
                        <Minus className="h-3.5 w-3.5" />
                      </button>
                      <span className="text-xs font-bold">{qty}</span>
                      <button
                        onClick={() => updateCartQty(item.id, 1)}
                        aria-label={`Increase quantity of ${item.name}`}
                        className="p-0.5 cursor-pointer"
                      >
                        <Plus className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </StudentMobileLayout>
  );
}
