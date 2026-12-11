/**
 * LEGACY: the old individual-order Gate Windows page (fixed ₹45 fee, headcount caps). It is no longer routed;
 * /student/gate-windows now renders StudentPooledPage, which uses the same pooled windows as the group chat.
 */
import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import {
  ArrowLeft,
  Bell,
  CheckCircle2,
  ChevronRight,
  Clock,
  MapPin,
  MessageSquare,
  Minus,
  Package,
  Plus,
  PlusCircle,
  RefreshCw,
  Search,
  ShieldAlert,
  ShoppingBag,
  Sparkles,
  Star,
  Truck,
  Users,
  Utensils,
} from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';
import { useLivePolling } from '../hooks/useLivePolling';
import WindowChatPanel from '../components/student/WindowChatPanel';

const CATEGORIES = ['All', 'Biryani', 'Pizza', 'Noodles', 'Burgers', 'Tiffins', 'Rolls', 'Momos', 'Desserts'];

const TIME_SLOTS = [
  { startMinuteOffset: 0, label: '8:00 PM–8:15 PM', windowId: 'WIN-2000-2015' },
  { startMinuteOffset: 15, label: '8:15 PM–8:30 PM', windowId: 'WIN-2015-2030' },
  { startMinuteOffset: 30, label: '8:30 PM–8:45 PM', windowId: 'WIN-2030-2045' },
  { startMinuteOffset: 45, label: '8:45 PM–9:00 PM', windowId: 'WIN-2045-2100' },
  { startMinuteOffset: 60, label: '9:00 PM–9:15 PM', windowId: 'WIN-2100-2115' },
  { startMinuteOffset: 75, label: '9:15 PM–9:30 PM', windowId: 'WIN-2115-2130' },
  { startMinuteOffset: 90, label: '9:30 PM–9:45 PM', windowId: '' },
  { startMinuteOffset: 105, label: '9:45 PM–10:00 PM', windowId: '' },
  { startMinuteOffset: 120, label: '10:00 PM–10:15 PM', windowId: '' },
  { startMinuteOffset: 135, label: '10:15 PM–10:30 PM', windowId: '' },
];

const LIFECYCLE_STEPS = [
  { key: 'PLACED', label: 'Placed' },
  { key: 'BATCH_ASSIGNED', label: 'Slot Locked' },
  { key: 'PICKUP_IN_PROGRESS', label: 'Picked Up' },
  { key: 'AT_CAMPUS_GATE', label: 'At Gate' },
  { key: 'DELIVERED', label: 'Delivered' },
];

function CapacityBar({ current, max = 15 }) {
  const pct = Math.min(100, Math.round((current / max) * 100));
  const barColor =
    current >= max ? 'bg-rose-500' : current >= 12 ? 'bg-amber-500' : 'bg-[#FC8019]';
  return (
    <div className="space-y-1">
      <div className="flex items-center justify-between text-[11px]">
        <span className="font-semibold text-slate-700">
          Item Capacity: <strong>{current}/{max}</strong> individual food items
        </span>
        <span className={`font-bold ${current >= max ? 'text-rose-600' : 'text-emerald-700'}`}>
          {current >= max ? 'Full' : `${max - current} left`}
        </span>
      </div>
      <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
        <div className={`h-full rounded-full transition-all ${barColor}`} style={{ width: `${pct}%` }} />
      </div>
    </div>
  );
}

export default function StudentWebPage({ embedded = false }) {
  const location = useLocation();
  const {
    students,
    activeStudent,
    setActiveStudent,
    gates,
    restrictions,
    mcpStatus,
    simState,
    notifications,
    cart,
    setCart,
    addToCart,
    updateCartQty,
    clearCart,
    activeGateWindowId,
    setActiveGateWindowId,
    triggerRefresh,
  } = useApp();

  // Lobby state
  const [windowsList, setWindowsList] = useState([]);
  const [lobbyLoading, setLobbyLoading] = useState(true);
  const lobbyMode = new URLSearchParams(location.search).get('mode') === 'create' ? 'create' : 'join';
  const [gateFilter, setGateFilter] = useState('ALL');
  const [lobbyBusy, setLobbyBusy] = useState(false);
  const [lobbyError, setLobbyError] = useState('');

  // Create Window form state
  const [createGateId, setCreateGateId] = useState('GATE-KL-MAIN');
  const [createSlotOffset, setCreateSlotOffset] = useState(60); // 9:00 PM-9:15 PM
  const [createTitle, setCreateTitle] = useState('');

  // Active Window Workspace state
  const [activeWindowDetail, setActiveWindowDetail] = useState(null); // { window, chatMessages }
  const [workspaceTab, setWorkspaceTab] = useState('restaurants'); // 'restaurants' | 'cart' | 'orders' | 'chat'
  const [chatBusy, setChatBusy] = useState(false);
  const [bannerNotice, setBannerNotice] = useState('');

  // Restaurant & Menu Browsing inside window
  const [searchQuery, setSearchQuery] = useState('');
  const [category, setCategory] = useState('All');
  const [vegOnly, setVegOnly] = useState(false);
  const [restaurants, setRestaurants] = useState([]);
  const [catalogMeta, setCatalogMeta] = useState({ dataSource: 'SIMULATED_DEMO', fallbackReason: '' });
  const [restaurantsLoading, setRestaurantsLoading] = useState(false);
  const [selectedRestaurant, setSelectedRestaurant] = useState(null);
  const [menuItems, setMenuItems] = useState([]);
  const [menuLoading, setMenuLoading] = useState(false);
  const [menuError, setMenuError] = useState('');

  // Cart & Individual Order Placement state
  const [coupons, setCoupons] = useState([]);
  const [confirmedCheck, setConfirmedCheck] = useState(false);
  const [paymentMethod, setPaymentMethod] = useState('UPI');
  const [placingOrder, setPlacingOrder] = useState(false);
  const [orderError, setOrderError] = useState('');

  // Delivery Tracking state
  const [studentOrders, setStudentOrders] = useState([]);
  const [selectedOrderId, setSelectedOrderId] = useState(null);
  const [selectedOrderDetail, setSelectedOrderDetail] = useState(null);
  const [orderTimeline, setOrderTimeline] = useState([]);
  const [availableSlotsForEdit, setAvailableSlotsForEdit] = useState([]);
  const [trackingBusy, setTrackingBusy] = useState(false);
  const [trackingMsg, setTrackingMsg] = useState('');

  const activeWindow = activeWindowDetail?.window || null;
  const chatMessages = activeWindowDetail?.chatMessages || [];

  const personalCartCount = useMemo(
    () =>
      cart.items.reduce((s, i) => s + i.quantity, 0) +
      (cart.secondItems || []).reduce((s, i) => s + i.quantity, 0),
    [cart.items, cart.secondItems]
  );

  const personalCartTotal = useMemo(
    () =>
      cart.items.reduce((s, i) => s + i.unitPriceInr * i.quantity, 0) +
      (cart.secondItems || []).reduce((s, i) => s + i.unitPriceInr * i.quantity, 0),
    [cart.items, cart.secondItems]
  );

  // Sync default gate when gates load
  useEffect(() => {
    if (gates.length > 0 && !gates.some((g) => g.id === createGateId)) {
      setCreateGateId(gates[0].id);
    }
  }, [gates, createGateId]);

  const fetchWindowsLobby = useCallback(async () => {
    try {
      const list = await api.getStudentWindows();
      setWindowsList(list || []);
      setLobbyError('');
    } catch (e) {
      setLobbyError(e.message || 'Could not load gate windows');
    } finally {
      setLobbyLoading(false);
    }
  }, []);

  const fetchActiveWindow = useCallback(async (winId) => {
    if (!winId) return;
    try {
      const detail = await api.getStudentWindow(winId);
      setActiveWindowDetail(detail);
    } catch {
      // Keep last known window detail on transient poll glitch
    }
  }, []);

  const fetchStudentOrders = useCallback(async () => {
    try {
      const list = await api.getOrders(activeStudent.id);
      setStudentOrders(list || []);
      const targetId =
        selectedOrderId && (list || []).some((o) => o.id === selectedOrderId)
          ? selectedOrderId
          : list?.[0]?.id;
      if (targetId) {
        const res = await api.getOrder(targetId);
        setSelectedOrderDetail(res.order);
        setOrderTimeline(res.timeline || []);
        if (res.order?.gateId) {
          const wins = await api.getWindows(res.order.gateId, res.order.restaurantId || '');
          setAvailableSlotsForEdit(wins || []);
        }
      } else {
        setSelectedOrderDetail(null);
        setOrderTimeline([]);
      }
    } catch {
      // Ignore transient poll errors
    }
  }, [activeStudent.id, selectedOrderId]);

  useEffect(() => {
    fetchWindowsLobby();
  }, [fetchWindowsLobby]);

  useEffect(() => {
    if (activeGateWindowId) {
      fetchActiveWindow(activeGateWindowId);
      fetchStudentOrders();
    }
  }, [activeGateWindowId, fetchActiveWindow, fetchStudentOrders]);

  useLivePolling(
    () => {
      if (activeGateWindowId) {
        fetchActiveWindow(activeGateWindowId);
        fetchStudentOrders();
      } else {
        fetchWindowsLobby();
      }
    },
    2200,
    true
  );

  // Load restaurants when entering a window
  const loadRestaurants = useCallback(async (q = '') => {
    setRestaurantsLoading(true);
    try {
      const res = await api.mcpSearchRestaurants(q);
      setRestaurants(res.restaurants || []);
      setCatalogMeta({
        dataSource: res.dataSource || 'SIMULATED_DEMO',
        fallbackReason: res.fallbackReason || '',
      });
    } catch {
      try {
        const fallback = await api.getRestaurants();
        setRestaurants(fallback || []);
      } catch {
        setRestaurants([]);
      }
    } finally {
      setRestaurantsLoading(false);
    }
  }, []);

  useEffect(() => {
    if (activeGateWindowId) {
      loadRestaurants('');
    }
  }, [activeGateWindowId, loadRestaurants]);

  // Load coupons when primary restaurant in cart changes
  useEffect(() => {
    if (cart.restaurant?.id) {
      api
        .mcpCoupons(cart.restaurant.id)
        .then((r) => setCoupons(r.coupons || []))
        .catch(() => setCoupons([]));
    } else {
      setCoupons([]);
    }
  }, [cart.restaurant?.id]);

  const enterWindowWorkspace = (detail, noticeText = '') => {
    const win = detail.window;
    setActiveWindowDetail(detail);
    setActiveGateWindowId(win.id);
    setWorkspaceTab('restaurants');
    setSelectedRestaurant(null);
    setConfirmedCheck(false);
    setOrderError('');
    setBannerNotice(noticeText);
    setCart((prev) => ({
      ...prev,
      deliveryMode: 'GATE_WINDOW',
      gateId: win.gateId,
      windowId: win.windowId,
      windowLabel: win.windowLabel,
    }));
  };

  const handleJoinWindow = async (win) => {
    setLobbyBusy(true);
    setLobbyError('');
    try {
      const detail = await api.joinStudentWindow(win.id, {
        studentId: activeStudent.id,
        studentName: activeStudent.name,
      });
      enterWindowWorkspace(
        detail,
        `Joined ${detail.window.gateName} (${detail.window.windowLabel}) — separate group chat is ready!`
      );
    } catch (e) {
      setLobbyError(e.message || 'Could not join gate window');
    } finally {
      setLobbyBusy(false);
    }
  };

  const handleCreateWindow = async (e) => {
    e.preventDefault();
    setLobbyBusy(true);
    setLobbyError('');
    try {
      const chosenSlot = TIME_SLOTS.find((s) => s.startMinuteOffset === createSlotOffset);
      const detail = await api.createStudentWindow({
        gateId: createGateId,
        windowId: chosenSlot?.windowId || '',
        startMinuteOffset: createSlotOffset,
        title: createTitle.trim(),
        studentId: activeStudent.id,
        studentName: activeStudent.name,
      });
      setWindowsList((prev) =>
        [
          ...prev.filter((window) => window.id !== detail.window.id),
          detail.window,
        ].sort(
          (a, b) =>
            a.startMinuteOffset - b.startMinuteOffset ||
            new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime()
        )
      );
      setCreateTitle('');
      enterWindowWorkspace(
        detail,
        `Created Gate Window for ${detail.window.gateName} (${detail.window.windowLabel}) — separate group chat opened!`
      );
    } catch (err) {
      setLobbyError(err.message || 'Could not create gate window');
    } finally {
      setLobbyBusy(false);
    }
  };

  const handleLeaveWindowView = () => {
    setActiveGateWindowId(null);
    setActiveWindowDetail(null);
    setSelectedRestaurant(null);
    setBannerNotice('');
    fetchWindowsLobby();
  };

  const handleSendChat = async (text) => {
    if (!activeWindow) return;
    setChatBusy(true);
    try {
      const detail = await api.sendStudentWindowChat(activeWindow.id, {
        studentId: activeStudent.id,
        studentName: activeStudent.name,
        text,
      });
      setActiveWindowDetail(detail);
    } catch (e) {
      setBannerNotice(e.message || 'Could not send message');
    } finally {
      setChatBusy(false);
    }
  };

  const openRestaurantMenu = async (rest) => {
    setSelectedRestaurant(rest);
    setMenuLoading(true);
    setMenuError('');
    try {
      const res = await api.mcpRestaurantMenu(rest.id);
      if (res.items) {
        setMenuItems(res.items);
      } else if (res.categories) {
        setMenuItems(res.categories.flatMap((c) => c.items || []));
      } else {
        setMenuItems([]);
      }
    } catch (e) {
      setMenuError(e.message || 'Could not load restaurant menu');
      setMenuItems([]);
    } finally {
      setMenuLoading(false);
    }
  };

  const remainingCapacity = activeWindow
    ? Math.max(0, (activeWindow.maxItemCapacity || 15) - (activeWindow.currentItemCount || 0))
    : 15;

  const canAddOneMoreToCart = personalCartCount < remainingCapacity;

  const handleAddItem = (rest, item) => {
    if (!canAddOneMoreToCart) {
      setBannerNotice(
        `Capacity reached: this Gate Window allows max ${activeWindow?.maxItemCapacity || 15} individual food items (${remainingCapacity} remaining).`
      );
      return;
    }
    setBannerNotice('');
    addToCart(rest, item);
  };

  const handleStepQty = (itemId, delta) => {
    if (delta > 0 && !canAddOneMoreToCart) {
      setBannerNotice(
        `Capacity reached: only ${remainingCapacity} item slot(s) left in this Gate Window.`
      );
      return;
    }
    setBannerNotice('');
    updateCartQty(itemId, delta);
  };

  const getItemQtyInCart = (itemId) => {
    const p = cart.items.find((i) => i.menuItemId === itemId)?.quantity || 0;
    const s = (cart.secondItems || []).find((i) => i.menuItemId === itemId)?.quantity || 0;
    return p + s;
  };

  const handlePlaceIndividualOrder = async () => {
    if (!activeWindow || !cart.restaurant || cart.items.length === 0) return;
    if (personalCartCount > remainingCapacity) {
      setOrderError(
        `Your cart has ${personalCartCount} items, but only ${remainingCapacity} item slot(s) remain in this window (max 15).`
      );
      return;
    }
    setOrderError('');
    setPlacingOrder(true);
    try {
      const ts = Date.now();
      const placed = await api.placeOrder({
        clientRequestId: `SW-${activeWindow.id}-${activeStudent.id}-${ts}`,
        studentId: activeStudent.id,
        studentName: activeStudent.name,
        restaurantId: cart.restaurant.id,
        restaurantName: cart.restaurant.name,
        prepTimeMinutes: cart.restaurant.avgPrepMinutes || 15,
        deliveryMode: 'GATE_WINDOW',
        gateId: activeWindow.gateId,
        windowId: activeWindow.windowId,
        gateWindowId: activeWindow.id,
        paymentMethod,
        userConfirmed: confirmedCheck,
        useLiveSwiggyMcp: false,
        autoOptimize: true,
        items: cart.items,
      });

      if (cart.secondRestaurant && (cart.secondItems || []).length > 0) {
        await api.placeOrder({
          clientRequestId: `SW-${activeWindow.id}-${activeStudent.id}-${ts}-R2`,
          studentId: activeStudent.id,
          studentName: activeStudent.name,
          restaurantId: cart.secondRestaurant.id,
          restaurantName: cart.secondRestaurant.name,
          prepTimeMinutes: cart.secondRestaurant.avgPrepMinutes || 15,
          deliveryMode: 'GATE_WINDOW',
          gateId: activeWindow.gateId,
          windowId: activeWindow.windowId,
          gateWindowId: activeWindow.id,
          paymentMethod,
          userConfirmed: confirmedCheck,
          useLiveSwiggyMcp: false,
          autoOptimize: true,
          items: cart.secondItems,
        });
      }

      clearCart();
      setConfirmedCheck(false);
      setSelectedOrderId(placed.id);
      await Promise.all([fetchActiveWindow(activeWindow.id), fetchStudentOrders()]);
      triggerRefresh();
      setWorkspaceTab('orders');
      setBannerNotice(`Order ${placed.id} placed! Posted confirmation in the window group chat.`);
    } catch (e) {
      setOrderError(e.message || 'Order failed');
    } finally {
      setPlacingOrder(false);
    }
  };

  const handleModifyOrderWindow = async (payload) => {
    if (!selectedOrderDetail) return;
    setTrackingBusy(true);
    setTrackingMsg('');
    try {
      await api.modifyOrderWindow(selectedOrderDetail.id, payload);
      await Promise.all([fetchStudentOrders(), fetchActiveWindow(activeWindow?.id)]);
      triggerRefresh();
      setTrackingMsg(
        payload.deliveryMode === 'ASAP'
          ? 'Switched order to Standard ASAP Delivery.'
          : 'Updated delivery slot and re-ran optimizer.'
      );
    } catch (e) {
      setTrackingMsg(e.message || 'Could not update order');
    } finally {
      setTrackingBusy(false);
    }
  };

  const filteredLobbyWindows = useMemo(() => {
    if (gateFilter === 'ALL') return windowsList;
    return windowsList.filter((w) => w.gateId === gateFilter);
  }, [windowsList, gateFilter]);

  const visibleRestaurants = useMemo(() => {
    return restaurants.filter((r) => {
      if (category !== 'All') {
        const hay = `${r.name || ''} ${
          Array.isArray(r.cuisines) ? r.cuisines.join(' ') : r.cuisineSummary || ''
        }`.toLowerCase();
        if (!hay.includes(category.toLowerCase())) return false;
      }
      return true;
    });
  }, [restaurants, category]);

  const visibleMenuItems = useMemo(() => {
    if (!vegOnly) return menuItems;
    return menuItems.filter((i) => i.veg ?? i.isVeg ?? true);
  }, [menuItems, vegOnly]);

  const studentNotifs = useMemo(
    () => notifications.filter((n) => n.studentId === activeStudent.id),
    [notifications, activeStudent.id]
  );

  const isActiveStudentParticipant = useMemo(() => {
    if (!activeWindow) return false;
    return (activeWindow.participants || []).some((p) => p.id === activeStudent.id);
  }, [activeWindow, activeStudent.id]);

  const taxes = Math.round(personalCartTotal * 0.05 * 100) / 100;
  const deliveryFee = 45;
  const couponBonus = cart.couponDiscount || 0;
  const payableTotal = Math.max(0, personalCartTotal + taxes + deliveryFee - couponBonus);

  const currentStepIdx = selectedOrderDetail
    ? Math.max(0, LIFECYCLE_STEPS.findIndex((s) => s.key === selectedOrderDetail.status))
    : 0;
  const canModifyOrder =
    selectedOrderDetail &&
    !['PICKUP_IN_PROGRESS', 'AT_CAMPUS_GATE', 'DELIVERED'].includes(selectedOrderDetail.status);

  return (
    <div className={embedded ? 'space-y-4' : 'mx-auto max-w-7xl px-4 py-6 space-y-5'}>
      {/* Top Swiggy Student Bar */}
      {!embedded && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white px-4 py-3 shadow-xs">
          <div className="flex items-center gap-3 min-w-0">
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-[#FC8019] text-white shadow-sm">
              <MapPin className="h-5 w-5" />
            </div>
            <div className="min-w-0">
              <div className="flex items-center gap-2 flex-wrap">
                <span className="font-display text-base font-extrabold text-slate-900">
                  Hi, {activeStudent.name}
                </span>
                <span className="rounded-full bg-orange-50 border border-orange-200 px-2 py-0.5 text-[10px] font-bold text-[#FC8019]">
                  Swiggy Student Web
                </span>
              </div>
              <p className="text-xs text-slate-500 truncate">
                {activeStudent.hostelBlock || 'Campus Hostel'} • Gate-Permitted Delivery Model
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2.5 py-1 font-mono text-xs font-bold text-slate-700">
              <Clock className="h-3.5 w-3.5 text-[#FC8019]" />
              {simState.simTimeStr}
            </span>
            <span
              className={`rounded-full px-2.5 py-1 text-xs font-semibold ${
                mcpStatus.connected ? 'bg-emerald-100 text-emerald-800' : 'bg-amber-100 text-amber-800'
              }`}
            >
              {mcpStatus.connected ? 'Live Swiggy MCP' : 'Demo Catalog'}
            </span>
            <label htmlFor="active-student-select" className="sr-only">
              Active Student Persona
            </label>
            <select
              id="active-student-select"
              name="activeStudentId"
              value={activeStudent.id}
              onChange={(e) => {
                const found = students.find((s) => s.id === e.target.value);
                if (found) setActiveStudent(found);
              }}
              className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-bold text-slate-800 focus:border-[#FC8019] focus:outline-none"
            >
              {students.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name} ({s.hostelBlock})
                </option>
              ))}
            </select>
            <Link
              to="/student/orders"
              className="inline-flex items-center gap-1 rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-xs font-bold text-slate-700 hover:border-[#FC8019] hover:text-[#FC8019] transition"
            >
              <Bell className="h-3.5 w-3.5 text-[#FC8019]" />
              All Orders
            </Link>
          </div>
        </div>
      )}

      {/* ===================================================================== */}
      {/* LOBBY VIEW: Join Existing Gate Window OR Create New Gate Window       */}
      {/* ===================================================================== */}
      {!activeWindow ? (
        <div className="space-y-6">
          {/* Swiggy Orange Hero */}
          <div className={`rounded-3xl bg-gradient-to-br from-slate-900 via-slate-900 to-orange-950 ${embedded ? 'p-4' : 'p-6'} text-white shadow-lg`}>
            <div className="flex flex-wrap items-center justify-between gap-4">
              <div className="max-w-2xl space-y-2">
                <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FC8019] px-3 py-1 text-[11px] font-bold uppercase tracking-wide text-white">
                  <Sparkles className="h-3.5 w-3.5" /> Hostel Gate Delivery Windows
                </span>
                <h1 className={`font-display ${embedded ? 'text-xl' : 'text-2xl sm:text-3xl'} font-extrabold tracking-tight`}>
                  Order together at your campus gate, Swiggy-style.
                </h1>
                <p className="text-sm text-slate-300">
                  Join an active gate window or create a new one. Every window has its own private group chat, a
                  15-item food capacity limit, personal carts, individual orders, and live gate delivery tracking.
                </p>
              </div>
              <div className="rounded-2xl border border-white/15 bg-white/10 px-4 py-3 text-xs space-y-1">
                <div className="font-bold text-orange-300">Window Capacity Rule</div>
                <div className="text-slate-200">Max 15 individual food items per gate window</div>
                <div className="text-slate-300">Separate group chat created automatically</div>
              </div>
            </div>
          </div>

          {lobbyError && (
            <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-xs font-semibold text-rose-800">
              {lobbyError}
            </div>
          )}

          {/* JOIN EXISTING GATE WINDOW LIST */}
          {lobbyMode === 'join' && (
            <div className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex flex-wrap items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => setGateFilter('ALL')}
                    className={`rounded-full px-3.5 py-1.5 text-xs font-bold border transition cursor-pointer ${
                      gateFilter === 'ALL'
                        ? 'bg-[#FC8019] border-[#FC8019] text-white'
                        : 'bg-white border-slate-200 text-slate-600 hover:border-slate-300'
                    }`}
                  >
                    All Gates ({windowsList.length})
                  </button>
                  {gates.map((g) => (
                    <button
                      key={g.id}
                      type="button"
                      onClick={() => setGateFilter(g.id)}
                      className={`rounded-full px-3.5 py-1.5 text-xs font-bold border transition cursor-pointer ${
                        gateFilter === g.id
                          ? 'bg-[#FC8019] border-[#FC8019] text-white'
                          : 'bg-white border-slate-200 text-slate-600 hover:border-slate-300'
                      }`}
                    >
                      {g.name}
                    </button>
                  ))}
                </div>
                <button
                  type="button"
                  onClick={fetchWindowsLobby}
                  className="inline-flex items-center gap-1 text-xs font-bold text-slate-600 hover:text-[#FC8019] cursor-pointer"
                >
                  <RefreshCw className="h-3.5 w-3.5" /> Refresh
                </button>
              </div>

              {lobbyLoading ? (
                <div className="rounded-2xl border border-slate-200 bg-white p-10 text-center text-sm text-slate-500">
                  Loading available gate windows...
                </div>
              ) : filteredLobbyWindows.length === 0 ? (
                <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-6 text-center">
                  <p className="text-sm font-semibold text-slate-600">
                    No gate windows found for this filter. Use the Create New Gate Window option on Student Home to start one.
                  </p>
                </div>
              ) : (
                <div className={`grid gap-4 ${embedded ? 'grid-cols-1' : 'md:grid-cols-2'}`}>
                  {filteredLobbyWindows.map((w) => {
                    const itemCapacityFull = w.remainingItemCapacity === 0;
                    const remainingParticipantCapacity =
                      w.remainingParticipantCapacity ??
                      Math.max(0, (w.maxItemCapacity || 15) - (w.participantCount || 0));
                    const participantCapacityFull = remainingParticipantCapacity === 0;
                    const isFull = itemCapacityFull || participantCapacityFull;
                    const isTerminated = w.status === 'TERMINATED';
                    const alreadyJoined = (w.participants || []).some((p) => p.id === activeStudent.id);
                    const joinedAnotherWindow = windowsList.some(
                      (other) =>
                        other.id !== w.id &&
                        other.status !== 'TERMINATED' &&
                        (other.participants || []).some((p) => p.id === activeStudent.id)
                    );
                    const canEnter = !isTerminated && (alreadyJoined || (!joinedAnotherWindow && !isFull));
                    return (
                      <div
                        key={w.id}
                        className="flex flex-col justify-between rounded-2xl border border-slate-200 bg-white p-5 shadow-xs hover:border-[#FC8019] transition space-y-4"
                      >
                        <div className="space-y-3">
                          <div className="flex items-start justify-between gap-2">
                            <div>
                              <span className="inline-flex items-center gap-1 text-[11px] font-bold uppercase tracking-wide text-[#FC8019]">
                                <MapPin className="h-3.5 w-3.5" /> {w.gateName}
                              </span>
                              <h3 className="font-display text-base font-extrabold text-slate-900 mt-0.5">
                                {w.title}
                              </h3>
                            </div>
                            <span
                              className={`rounded-full px-2.5 py-0.5 text-[11px] font-bold shrink-0 ${
                                isTerminated
                                  ? 'bg-slate-200 text-slate-700'
                                  : isFull
                                  ? 'bg-rose-100 text-rose-800'
                                  : 'bg-emerald-100 text-emerald-800'
                              }`}
                            >
                              {isTerminated
                                ? 'TERMINATED'
                                : joinedAnotherWindow && !alreadyJoined
                                ? 'IN ANOTHER WINDOW'
                                : isFull
                                ? itemCapacityFull
                                  ? `FULL (${w.currentItemCount}/${w.maxItemCapacity || 15} items)`
                                  : `FULL (${w.participantCount}/${w.maxItemCapacity || 15} students)`
                                : 'OPEN'}
                            </span>
                          </div>

                          <div className="grid grid-cols-2 gap-2 text-xs">
                            <div className="rounded-xl bg-slate-50 px-3 py-2">
                              <div className="text-[10px] font-semibold uppercase text-slate-400">
                                Delivery Time
                              </div>
                              <div className="font-bold text-slate-900 flex items-center gap-1 mt-0.5">
                                <Clock className="h-3.5 w-3.5 text-[#FC8019]" />
                                {w.windowLabel}
                              </div>
                            </div>
                            <div className="rounded-xl bg-slate-50 px-3 py-2">
                              <div className="text-[10px] font-semibold uppercase text-slate-400">
                                Participants
                              </div>
                              <div className="font-bold text-slate-900 flex items-center gap-1 mt-0.5">
                                <Users className="h-3.5 w-3.5 text-[#FC8019]" />
                                {w.participantCount}/{w.maxItemCapacity || 15} students
                              </div>
                            </div>
                          </div>

                          {/* Participants Chips */}
                          <div className="flex flex-wrap gap-1.5">
                            {(w.participants || []).map((p) => (
                              <span
                                key={p.id}
                                className={`rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                                  p.id === activeStudent.id
                                    ? 'bg-orange-100 text-orange-900 border border-orange-300'
                                    : 'bg-slate-100 text-slate-700'
                                }`}
                              >
                                {p.name}
                                {p.itemCount > 0 ? ` (${p.itemCount})` : ''}
                              </span>
                            ))}
                          </div>

                          {/* Item Capacity Progress */}
                          <CapacityBar current={w.currentItemCount} max={w.maxItemCapacity || 15} />
                        </div>

                        <div className="flex items-center justify-between gap-3 border-t border-slate-100 pt-3">
                          <span className="inline-flex items-center gap-1 text-[11px] text-slate-500">
                            <MessageSquare className="h-3.5 w-3.5 text-[#FC8019]" />
                            {w.chatMessageCount || 1} chat msg{(w.chatMessageCount || 1) === 1 ? '' : 's'}
                          </span>
                          <button
                            type="button"
                            disabled={lobbyBusy || !canEnter}
                            onClick={() => handleJoinWindow(w)}
                            className="inline-flex items-center gap-1.5 rounded-xl bg-[#FC8019] px-4 py-2 text-xs font-extrabold text-white shadow-xs hover:bg-orange-600 transition cursor-pointer disabled:bg-slate-200 disabled:text-slate-500 disabled:cursor-not-allowed"
                          >
                            {isTerminated
                              ? 'Window Terminated'
                              : joinedAnotherWindow && !alreadyJoined
                              ? 'Already in Another Window'
                              : alreadyJoined
                              ? 'Enter Window & Chat'
                              : isFull
                                ? 'Window Full (15/15)'
                                : 'Join Window & Open Chat'}
                            <ChevronRight className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          )}

          {/* CREATE NEW GATE WINDOW FORM */}
          {lobbyMode === 'create' && (
            <form
              onSubmit={handleCreateWindow}
              className={`rounded-2xl border border-slate-200 bg-white ${embedded ? 'p-4' : 'p-6'} shadow-xs space-y-5`}
            >
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-4">
                <div>
                  <h3 className="font-display text-lg font-extrabold text-slate-900">
                    Create a New Gate Window
                  </h3>
                  <p className="text-xs text-slate-500">
                    Starts an open gate delivery window (max 15 individual food items) with its own separate group chat.
                  </p>
                </div>
                <span className="rounded-full bg-orange-50 border border-orange-200 px-3 py-1 text-xs font-bold text-[#FC8019]">
                  Max 15 Food Items
                </span>
              </div>

              {/* Step 1: Select Gate */}
              <div className="space-y-2">
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-600">
                  1. Select Campus Gate
                </label>
                <div className={`grid gap-2.5 ${embedded ? 'grid-cols-1' : 'sm:grid-cols-2'}`}>
                  {gates.map((g) => {
                    const selected = createGateId === g.id;
                    const restr = restrictions.find((r) => r.gateId === g.id);
                    return (
                      <button
                        key={g.id}
                        type="button"
                        onClick={() => setCreateGateId(g.id)}
                        className={`text-left rounded-xl border-2 p-3.5 transition cursor-pointer space-y-1 ${
                          selected
                            ? 'border-[#FC8019] bg-orange-50/50'
                            : 'border-slate-200 bg-white hover:border-slate-300'
                        }`}
                      >
                        <div className="flex items-center justify-between">
                          <span className="font-display text-sm font-bold text-slate-900 flex items-center gap-1.5">
                            <MapPin className="h-4 w-4 text-[#FC8019]" /> {g.name}
                          </span>
                          {selected && <CheckCircle2 className="h-4 w-4 text-[#FC8019]" />}
                        </div>
                        <p className="text-[11px] text-slate-500">{g.pickupInstructions}</p>
                        {restr && (
                          <p className="text-[10px] font-semibold text-amber-800 bg-amber-50 rounded px-2 py-0.5">
                            ⏰ {restr.description}
                          </p>
                        )}
                      </button>
                    );
                  })}
                </div>
              </div>

              {/* Step 2: Select Delivery Time */}
              <div className="space-y-2">
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-600">
                  2. Select 15-Minute Delivery Time
                </label>
                <div className={`grid grid-cols-2 ${embedded ? '' : 'sm:grid-cols-3 md:grid-cols-5'} gap-2`}>
                  {TIME_SLOTS.map((slot) => {
                    const active = createSlotOffset === slot.startMinuteOffset;
                    return (
                      <button
                        key={slot.startMinuteOffset}
                        type="button"
                        onClick={() => setCreateSlotOffset(slot.startMinuteOffset)}
                        className={`rounded-xl border px-3 py-2.5 text-xs font-bold transition cursor-pointer text-center ${
                          active
                            ? 'border-[#FC8019] bg-[#FC8019] text-white shadow-xs'
                            : 'border-slate-200 bg-slate-50 text-slate-700 hover:border-[#FC8019]'
                        }`}
                      >
                        {slot.label}
                      </button>
                    );
                  })}
                </div>
              </div>

              {/* Step 3: Window Name */}
              <div className="space-y-1.5">
                <label htmlFor="create-window-title" className="block text-xs font-bold uppercase tracking-wider text-slate-600">
                  3. Window Name (Optional)
                </label>
                <input
                  id="create-window-title"
                  value={createTitle}
                  onChange={(e) => setCreateTitle(e.target.value)}
                  placeholder="e.g., Block A Biryani & Pizza Run"
                  className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm focus:border-[#FC8019] focus:bg-white focus:outline-none"
                />
              </div>

              <div className="flex flex-wrap items-center justify-between gap-3 pt-2 border-t border-slate-100">
                <div className="text-xs text-slate-500">
                  Creating as <strong className="text-slate-800">{activeStudent.name}</strong> • Separate group chat
                  opens automatically
                </div>
                <button
                  type="submit"
                  disabled={lobbyBusy}
                  className="inline-flex items-center gap-2 rounded-xl bg-[#FC8019] px-5 py-3 text-sm font-extrabold text-white shadow-md hover:bg-orange-600 transition cursor-pointer disabled:opacity-50"
                >
                  <PlusCircle className="h-4 w-4" />
                  {lobbyBusy ? 'Creating Window...' : 'Create Gate Window & Open Group Chat'}
                </button>
              </div>
            </form>
          )}
        </div>
      ) : (
        /* ===================================================================== */
        /* INSIDE ACTIVE GATE WINDOW: Ordering, Personal Cart, Tracking & Chat   */
        /* ===================================================================== */
        <div className="space-y-4">
          {/* Active Window Top Context Banner */}
          <div className="rounded-2xl border border-orange-200 bg-gradient-to-r from-orange-50 via-white to-orange-50/70 p-3 shadow-xs space-y-3">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div className="space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    onClick={handleLeaveWindowView}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs font-bold text-slate-700 hover:border-[#FC8019] hover:text-[#FC8019] cursor-pointer"
                  >
                    <ArrowLeft className="h-3.5 w-3.5" /> All Windows
                  </button>
                  <span className="rounded-full bg-[#FC8019] px-2.5 py-0.5 text-[10px] font-bold uppercase text-white">
                    Active Gate Window
                  </span>
                  <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-[10px] font-bold text-emerald-800">
                    Separate Group Chat Active
                  </span>
                </div>
                <h1 className="font-display text-lg sm:text-xl font-extrabold text-slate-900">
                  {activeWindow.title}
                </h1>
                <div className="flex flex-wrap items-center gap-3 text-xs text-slate-600">
                  <span className="inline-flex items-center gap-1 font-semibold">
                    <MapPin className="h-3.5 w-3.5 text-[#FC8019]" /> {activeWindow.gateName}
                  </span>
                  <span className="inline-flex items-center gap-1 font-semibold">
                    <Clock className="h-3.5 w-3.5 text-[#FC8019]" /> {activeWindow.windowLabel}
                  </span>
                  <span className="inline-flex items-center gap-1 font-semibold">
                    <Users className="h-3.5 w-3.5 text-[#FC8019]" /> {activeWindow.participantCount} participant
                    {activeWindow.participantCount === 1 ? '' : 's'}
                  </span>
                </div>
              </div>

              <div className="w-full sm:w-72">
                <CapacityBar
                  current={activeWindow.currentItemCount}
                  max={activeWindow.maxItemCapacity || 15}
                />
              </div>
            </div>

            {/* Participant Pills */}
            <div className="flex flex-wrap items-center gap-1.5 text-[11px]">
              <span className="font-bold text-slate-500 mr-1">In window:</span>
              {(activeWindow.participants || []).map((p) => (
                <span
                  key={p.id}
                  className={`rounded-full px-2.5 py-0.5 font-semibold ${
                    p.id === activeStudent.id
                      ? 'bg-[#FC8019] text-white'
                      : 'bg-white border border-slate-200 text-slate-700'
                  }`}
                >
                  {p.name}
                  {p.itemCount > 0 ? ` • ${p.itemCount} item${p.itemCount > 1 ? 's' : ''}` : ''}
                </span>
              ))}
              {!isActiveStudentParticipant && (
                <button
                  type="button"
                  onClick={() => handleJoinWindow(activeWindow)}
                  className="ml-auto rounded-full bg-slate-900 px-3 py-0.5 text-[11px] font-bold text-white hover:bg-slate-700 cursor-pointer"
                >
                  + Join Window as {activeStudent.name}
                </button>
              )}
            </div>
          </div>

          {bannerNotice && (
            <div className="flex items-center justify-between gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-2.5 text-xs font-semibold text-emerald-900">
              <span>{bannerNotice}</span>
              <button
                type="button"
                onClick={() => setBannerNotice('')}
                className="text-emerald-700 hover:underline cursor-pointer"
              >
                Dismiss
              </button>
            </div>
          )}

          {/* Mobile Quick Chat Preview Strip */}
          {workspaceTab !== 'chat' && (
            <button
              type="button"
              onClick={() => setWorkspaceTab('chat')}
              className={`${embedded ? '' : 'lg:hidden'} flex w-full items-center justify-between gap-2 rounded-xl border border-orange-200 bg-orange-50 px-3.5 py-2.5 text-left text-xs cursor-pointer`}
            >
              <div className="flex items-center gap-2 min-w-0">
                <MessageSquare className="h-4 w-4 text-[#FC8019] shrink-0" />
                <span className="truncate text-slate-800">
                  <strong>Window Group Chat ({chatMessages.length}):</strong>{' '}
                  {chatMessages[chatMessages.length - 1]?.messageText || 'Open separate chat'}
                </span>
              </div>
              <span className="font-bold text-[#FC8019] shrink-0">Open Chat →</span>
            </button>
          )}

          {/* Main 2-Column Workspace: Ordering/Cart/Tracking (Left) + Separate Group Chat (Right on lg+) */}
          <div className={`grid items-start ${embedded ? 'gap-4' : 'gap-5 lg:grid-cols-[minmax(0,1fr)_390px]'}`}>
            <div className="space-y-4 min-w-0">
              {/* Swiggy Workspace Tabs */}
              <div className="flex flex-wrap gap-2 rounded-2xl border border-slate-200 bg-white p-1.5 shadow-xs">
                <button
                  type="button"
                  onClick={() => setWorkspaceTab('restaurants')}
                  className={`flex-1 min-w-[120px] inline-flex items-center justify-center gap-1.5 rounded-xl px-3 py-2 text-xs font-bold transition cursor-pointer ${
                    workspaceTab === 'restaurants'
                      ? 'bg-[#FC8019] text-white shadow-xs'
                      : 'text-slate-600 hover:bg-slate-50'
                  }`}
                >
                  <Utensils className="h-3.5 w-3.5" />
                  Browse Food
                </button>
                <button
                  type="button"
                  onClick={() => setWorkspaceTab('cart')}
                  className={`flex-1 min-w-[120px] inline-flex items-center justify-center gap-1.5 rounded-xl px-3 py-2 text-xs font-bold transition cursor-pointer ${
                    workspaceTab === 'cart'
                      ? 'bg-[#FC8019] text-white shadow-xs'
                      : 'text-slate-600 hover:bg-slate-50'
                  }`}
                >
                  <ShoppingBag className="h-3.5 w-3.5" />
                  Personal Cart {personalCartCount > 0 ? `(${personalCartCount})` : ''}
                </button>
                <button
                  type="button"
                  onClick={() => setWorkspaceTab('orders')}
                  className={`flex-1 min-w-[120px] inline-flex items-center justify-center gap-1.5 rounded-xl px-3 py-2 text-xs font-bold transition cursor-pointer ${
                    workspaceTab === 'orders'
                      ? 'bg-[#FC8019] text-white shadow-xs'
                      : 'text-slate-600 hover:bg-slate-50'
                  }`}
                >
                  <Truck className="h-3.5 w-3.5" />
                  Track Deliveries ({studentOrders.length})
                </button>
                <button
                  type="button"
                  onClick={() => setWorkspaceTab('chat')}
                  className={`${embedded ? '' : 'lg:hidden'} flex-1 min-w-[120px] inline-flex items-center justify-center gap-1.5 rounded-xl px-3 py-2 text-xs font-bold transition cursor-pointer ${
                    workspaceTab === 'chat'
                      ? 'bg-[#FC8019] text-white shadow-xs'
                      : 'text-slate-600 hover:bg-slate-50'
                  }`}
                >
                  <MessageSquare className="h-3.5 w-3.5" />
                  Group Chat ({chatMessages.length})
                </button>
              </div>

              {/* TAB 1: BROWSE RESTAURANTS & MENU */}
              {workspaceTab === 'restaurants' && (
                <div className="space-y-4">
                  {!selectedRestaurant ? (
                    <>
                      {/* Search + Filters */}
                      <div className="rounded-2xl border border-slate-200 bg-white p-4 space-y-3 shadow-xs">
                        <form
                          onSubmit={(e) => {
                            e.preventDefault();
                            loadRestaurants(searchQuery);
                          }}
                          className="flex gap-2"
                        >
                          <div className="relative flex-1">
                            <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
                            <input
                              value={searchQuery}
                              onChange={(e) => setSearchQuery(e.target.value)}
                              placeholder="Search restaurants for biryani, pizza, noodles..."
                              className="w-full rounded-xl border border-slate-200 bg-slate-50 pl-9 pr-3 py-2 text-xs focus:border-[#FC8019] focus:bg-white focus:outline-none"
                            />
                          </div>
                          <button
                            type="submit"
                            className="rounded-xl bg-[#FC8019] px-4 py-2 text-xs font-bold text-white hover:bg-orange-600 cursor-pointer"
                          >
                            Search
                          </button>
                        </form>

                        <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
                          {CATEGORIES.map((c) => (
                            <button
                              key={c}
                              type="button"
                              onClick={() => setCategory(c)}
                              className={`shrink-0 rounded-full px-3 py-1 text-[11px] font-bold border transition cursor-pointer ${
                                category === c
                                  ? 'bg-[#FC8019] text-white border-[#FC8019]'
                                  : 'bg-white text-slate-600 border-slate-200 hover:border-slate-300'
                              }`}
                            >
                              {c}
                            </button>
                          ))}
                        </div>

                        <div className="flex items-center justify-between text-[11px] text-slate-500">
                          <span>
                            Source:{' '}
                            <strong className="text-slate-700">
                              {catalogMeta.dataSource === 'SWIGGY_MCP_LIVE'
                                ? 'Live Swiggy MCP'
                                : 'Campus Corridor Catalog'}
                            </strong>
                          </span>
                          <span>
                            Window slots left: <strong>{remainingCapacity - personalCartCount}</strong> of{' '}
                            {activeWindow.maxItemCapacity || 15}
                          </span>
                        </div>
                      </div>

                      {restaurantsLoading ? (
                        <div className="rounded-2xl border border-slate-200 bg-white p-10 text-center text-xs text-slate-500">
                          Loading restaurants...
                        </div>
                      ) : visibleRestaurants.length === 0 ? (
                        <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-10 text-center text-xs text-slate-500">
                          No restaurants matched your filter. Try selecting &quot;All&quot;.
                        </div>
                      ) : (
                        <div className={`grid gap-3 ${embedded ? 'grid-cols-1' : 'sm:grid-cols-2'}`}>
                          {visibleRestaurants.map((r) => (
                            <button
                              key={r.id}
                              type="button"
                              onClick={() => openRestaurantMenu(r)}
                              className="text-left rounded-2xl border border-slate-200 bg-white p-4 shadow-xs hover:border-[#FC8019] transition cursor-pointer flex flex-col justify-between space-y-3"
                            >
                              <div className="space-y-1">
                                <div className="flex items-start justify-between gap-2">
                                  <h3 className="font-display text-sm font-extrabold text-slate-900">
                                    {r.name}
                                  </h3>
                                  <span className="inline-flex items-center gap-0.5 rounded-lg bg-emerald-600 px-1.5 py-0.5 text-[11px] font-bold text-white shrink-0">
                                    <Star className="h-3 w-3 fill-white" /> {r.avgRating || r.rating || 4.4}
                                  </span>
                                </div>
                                <p className="text-xs text-slate-500 line-clamp-1">
                                  {Array.isArray(r.cuisines) ? r.cuisines.join(', ') : r.cuisineSummary}
                                </p>
                              </div>
                              <div className="flex items-center justify-between text-[11px] text-slate-600 pt-2 border-t border-slate-100">
                                <span className="inline-flex items-center gap-1 font-semibold">
                                  <Clock className="h-3 w-3 text-[#FC8019]" /> Prep ~
                                  {r.avgPrepMinutes || r.deliveryTimeMinutes || 15}m
                                </span>
                                <span className="font-bold text-[#FC8019] inline-flex items-center gap-0.5">
                                  Browse Menu <ChevronRight className="h-3.5 w-3.5" />
                                </span>
                              </div>
                            </button>
                          ))}
                        </div>
                      )}
                    </>
                  ) : (
                    /* RESTAURANT MENU VIEW */
                    <div className="space-y-3">
                      <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs space-y-2">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <button
                            type="button"
                            onClick={() => setSelectedRestaurant(null)}
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 text-xs font-bold text-slate-700 hover:border-[#FC8019] cursor-pointer"
                          >
                            <ArrowLeft className="h-3.5 w-3.5" /> All Restaurants
                          </button>
                          <label className="inline-flex items-center gap-1.5 text-xs font-bold text-slate-700 cursor-pointer">
                            <input
                              type="checkbox"
                              checked={vegOnly}
                              onChange={(e) => setVegOnly(e.target.checked)}
                            />
                            Veg Only
                          </label>
                        </div>
                        <div className="flex items-start justify-between gap-2 pt-1">
                          <div>
                            <h2 className="font-display text-lg font-extrabold text-slate-900">
                              {selectedRestaurant.name}
                            </h2>
                            <p className="text-xs text-slate-500">
                              {Array.isArray(selectedRestaurant.cuisines)
                                ? selectedRestaurant.cuisines.join(', ')
                                : selectedRestaurant.cuisineSummary}{' '}
                              • {selectedRestaurant.areaName || 'Campus Corridor'}
                            </p>
                          </div>
                          <span className="rounded-lg bg-emerald-600 px-2 py-0.5 text-xs font-bold text-white">
                            ★ {selectedRestaurant.avgRating || selectedRestaurant.rating || 4.4}
                          </span>
                        </div>
                        {!canAddOneMoreToCart && (
                          <div className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-xs font-semibold text-amber-900 flex items-center gap-2">
                            <ShieldAlert className="h-4 w-4 text-amber-600 shrink-0" />
                            <span>
                              Gate Window item limit reached ({activeWindow.currentItemCount} ordered +{' '}
                              {personalCartCount} in your cart = {activeWindow.maxItemCapacity || 15}/15 max).
                            </span>
                          </div>
                        )}
                      </div>

                      {menuError && (
                        <div className="rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs font-semibold text-rose-800">
                          {menuError}
                        </div>
                      )}

                      {menuLoading ? (
                        <div className="rounded-2xl border border-slate-200 bg-white p-10 text-center text-xs text-slate-500">
                          Loading menu items...
                        </div>
                      ) : visibleMenuItems.length === 0 ? (
                        <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-10 text-center text-xs text-slate-500">
                          No dishes match this filter.
                        </div>
                      ) : (
                        <div className="space-y-2.5">
                          {visibleMenuItems.map((item) => {
                            const qty = getItemQtyInCart(item.id);
                            const price = item.priceInr || item.price || 199;
                            const isVeg = item.veg ?? item.isVeg ?? true;
                            return (
                              <div
                                key={item.id}
                                className="flex items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-xs"
                              >
                                <div className="space-y-1 flex-1 min-w-0">
                                  <div className="flex items-center gap-2">
                                    <span
                                      className={`inline-block h-3 w-3 rounded-xs border-2 ${
                                        isVeg ? 'border-emerald-600' : 'border-red-600'
                                      }`}
                                      title={isVeg ? 'Veg' : 'Non-veg'}
                                    />
                                    {item.bestseller && (
                                      <span className="text-[10px] font-bold uppercase text-[#FC8019]">
                                        ★ Bestseller
                                      </span>
                                    )}
                                    <span className="text-[10px] text-slate-400">
                                      {item.category || 'Fresh'}
                                    </span>
                                  </div>
                                  <div className="text-sm font-bold text-slate-900">{item.name}</div>
                                  <div className="text-xs font-extrabold text-slate-800">₹{price}</div>
                                  {item.description && (
                                    <p className="text-[11px] text-slate-500 line-clamp-2">{item.description}</p>
                                  )}
                                </div>

                                <div className="shrink-0">
                                  {qty === 0 ? (
                                    <button
                                      type="button"
                                      disabled={!canAddOneMoreToCart}
                                      onClick={() => handleAddItem(selectedRestaurant, item)}
                                      className="rounded-xl border border-orange-300 bg-orange-50 px-5 py-2 text-xs font-extrabold text-[#FC8019] hover:bg-[#FC8019] hover:text-white transition cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
                                    >
                                      ADD
                                    </button>
                                  ) : (
                                    <div className="flex items-center gap-2.5 rounded-xl bg-[#FC8019] px-3 py-1.5 text-white shadow-xs">
                                      <button
                                        type="button"
                                        aria-label={`Remove one ${item.name}`}
                                        onClick={() => handleStepQty(item.id, -1)}
                                        className="cursor-pointer"
                                      >
                                        <Minus className="h-3.5 w-3.5" />
                                      </button>
                                      <span className="text-xs font-extrabold">{qty}</span>
                                      <button
                                        type="button"
                                        disabled={!canAddOneMoreToCart}
                                        aria-label={`Add one ${item.name}`}
                                        onClick={() => handleStepQty(item.id, 1)}
                                        className="cursor-pointer disabled:opacity-40"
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
                    </div>
                  )}
                </div>
              )}

              {/* TAB 2: PERSONAL CART & INDIVIDUAL ORDER PLACEMENT */}
              {workspaceTab === 'cart' && (
                <div className="space-y-4">
                  {cart.items.length === 0 ? (
                    <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-10 text-center space-y-3">
                      <ShoppingBag className="h-8 w-8 text-slate-300 mx-auto" />
                      <div className="text-sm font-bold text-slate-700">
                        {activeStudent.name}&apos;s personal cart is empty
                      </div>
                      <p className="text-xs text-slate-500">
                        Add dishes from any restaurant to place your individual order in this Gate Window.
                      </p>
                      <button
                        type="button"
                        onClick={() => setWorkspaceTab('restaurants')}
                        className="rounded-xl bg-[#FC8019] px-4 py-2 text-xs font-bold text-white hover:bg-orange-600 cursor-pointer"
                      >
                        Browse Restaurants
                      </button>
                    </div>
                  ) : (
                    <>
                      {/* Cart Items Card */}
                      <div className="rounded-2xl border border-slate-200 bg-white p-4 space-y-3 shadow-xs">
                        <div className="flex items-center justify-between">
                          <span className="text-xs font-extrabold uppercase tracking-wide text-slate-500">
                            {activeStudent.name}&apos;s Personal Cart • {cart.restaurant?.name}
                          </span>
                          <button
                            type="button"
                            onClick={clearCart}
                            className="text-xs font-bold text-rose-600 hover:underline cursor-pointer"
                          >
                            Clear Cart
                          </button>
                        </div>

                        {cart.items.map((item) => (
                          <div key={item.menuItemId} className="flex items-center justify-between gap-3 text-xs">
                            <div className="flex-1 min-w-0">
                              <div className="font-bold text-slate-900 truncate">{item.itemName}</div>
                              <div className="text-slate-500">₹{item.unitPriceInr} each</div>
                            </div>
                            <div className="flex items-center gap-2 rounded-lg border border-slate-200 px-2.5 py-1">
                              <button
                                type="button"
                                onClick={() => handleStepQty(item.menuItemId, -1)}
                                className="cursor-pointer"
                              >
                                <Minus className="h-3 w-3" />
                              </button>
                              <span className="font-bold">{item.quantity}</span>
                              <button
                                type="button"
                                disabled={!canAddOneMoreToCart}
                                onClick={() => handleStepQty(item.menuItemId, 1)}
                                className="cursor-pointer disabled:opacity-40"
                              >
                                <Plus className="h-3 w-3" />
                              </button>
                            </div>
                            <div className="w-16 text-right font-extrabold text-slate-900">
                              ₹{item.unitPriceInr * item.quantity}
                            </div>
                          </div>
                        ))}

                        {cart.secondRestaurant && (cart.secondItems || []).length > 0 && (
                          <div className="border-t border-dashed border-emerald-200 pt-3 space-y-2">
                            <div className="flex items-center justify-between text-xs font-bold text-emerald-800">
                              <span>2nd Restaurant • {cart.secondRestaurant.name}</span>
                              <span className="rounded-full bg-emerald-100 px-2 py-0.5 text-[10px]">
                                Same gate window
                              </span>
                            </div>
                            {cart.secondItems.map((item) => (
                              <div key={item.menuItemId} className="flex items-center justify-between gap-3 text-xs">
                                <div className="flex-1 min-w-0">
                                  <div className="font-bold text-slate-900 truncate">{item.itemName}</div>
                                  <div className="text-slate-500">₹{item.unitPriceInr} each</div>
                                </div>
                                <div className="flex items-center gap-2 rounded-lg border border-slate-200 px-2.5 py-1">
                                  <button
                                    type="button"
                                    onClick={() => handleStepQty(item.menuItemId, -1)}
                                    className="cursor-pointer"
                                  >
                                    <Minus className="h-3 w-3" />
                                  </button>
                                  <span className="font-bold">{item.quantity}</span>
                                  <button
                                    type="button"
                                    disabled={!canAddOneMoreToCart}
                                    onClick={() => handleStepQty(item.menuItemId, 1)}
                                    className="cursor-pointer disabled:opacity-40"
                                  >
                                    <Plus className="h-3 w-3" />
                                  </button>
                                </div>
                                <div className="w-16 text-right font-extrabold text-slate-900">
                                  ₹{item.unitPriceInr * item.quantity}
                                </div>
                              </div>
                            ))}
                          </div>
                        )}

                        <div className="rounded-xl bg-orange-50/70 border border-orange-200 px-3 py-2 text-[11px] text-orange-950 flex items-center justify-between">
                          <span>
                            Window capacity after order:{' '}
                            <strong>
                              {activeWindow.currentItemCount + personalCartCount}/
                              {activeWindow.maxItemCapacity || 15}
                            </strong>{' '}
                            items
                          </span>
                          <button
                            type="button"
                            onClick={() => {
                              setSelectedRestaurant(null);
                              setWorkspaceTab('restaurants');
                            }}
                            className="font-bold text-[#FC8019] hover:underline cursor-pointer"
                          >
                            + Add more
                          </button>
                        </div>
                      </div>

                      {/* Offers */}
                      {coupons.length > 0 && (
                        <div className="rounded-2xl border border-slate-200 bg-white p-4 space-y-2 text-xs shadow-xs">
                          <div className="font-bold text-slate-900">Available Offers</div>
                          {coupons.map((c, idx) => {
                            const code = c.code || c.id || `COUPON-${idx}`;
                            const applied = cart.couponCode === code;
                            return (
                              <button
                                key={code}
                                type="button"
                                onClick={() =>
                                  setCart((prev) => ({
                                    ...prev,
                                    couponCode: applied ? '' : code,
                                    couponDiscount: applied ? 0 : c.discountInr || 10,
                                  }))
                                }
                                className={`w-full text-left rounded-xl border p-2.5 flex items-center justify-between cursor-pointer ${
                                  applied
                                    ? 'border-emerald-500 bg-emerald-50'
                                    : 'border-slate-200 hover:border-[#FC8019]'
                                }`}
                              >
                                <div>
                                  <div className="font-bold text-slate-900">{c.title || code}</div>
                                  <div className="text-[11px] text-slate-500">{c.description}</div>
                                </div>
                                <span className="font-bold text-[#FC8019]">
                                  {applied ? 'Applied ✓' : 'Apply'}
                                </span>
                              </button>
                            );
                          })}
                        </div>
                      )}

                      {/* Bill Details & Individual Order Checkout */}
                      <div className="rounded-2xl border border-slate-200 bg-white p-4 space-y-3 text-xs shadow-xs">
                        <div className="font-bold text-slate-900">Individual Order Summary</div>
                        <div className="space-y-1.5 text-slate-600">
                          <div className="flex justify-between">
                            <span>Delivery Gate &amp; Window</span>
                            <strong className="text-slate-900">
                              {activeWindow.gateName} • {activeWindow.windowLabel}
                            </strong>
                          </div>
                          <div className="flex justify-between">
                            <span>Item Total ({personalCartCount} items)</span>
                            <span>₹{personalCartTotal.toFixed(2)}</span>
                          </div>
                          <div className="flex justify-between">
                            <span>Base Delivery Fee (₹41 if coordinated)</span>
                            <span>₹{deliveryFee.toFixed(2)}</span>
                          </div>
                          {couponBonus > 0 && (
                            <div className="flex justify-between text-emerald-700 font-semibold">
                              <span>Coupon ({cart.couponCode})</span>
                              <span>-₹{couponBonus.toFixed(2)}</span>
                            </div>
                          )}
                          <div className="flex justify-between">
                            <span>GST &amp; Restaurant Charges (5%)</span>
                            <span>₹{taxes.toFixed(2)}</span>
                          </div>
                          <div className="border-t border-slate-200 pt-2 flex justify-between text-sm font-extrabold text-slate-900">
                            <span>Total Payable</span>
                            <span>₹{payableTotal.toFixed(2)}</span>
                          </div>
                        </div>

                        <div className="space-y-1.5 pt-1">
                          <label htmlFor="sw-payment-method" className="block font-bold text-slate-800">
                            Payment Method
                          </label>
                          <select
                            id="sw-payment-method"
                            value={paymentMethod}
                            onChange={(e) => setPaymentMethod(e.target.value)}
                            className="w-full rounded-xl border border-slate-200 bg-slate-50 p-2.5 text-xs font-semibold"
                          >
                            <option value="UPI">UPI (Simulated Demo)</option>
                            <option value="Cash">Cash on Delivery (COD)</option>
                          </select>
                        </div>

                        <label className="flex items-start gap-2 rounded-xl border border-orange-200 bg-orange-50 p-3 text-xs text-orange-950 cursor-pointer">
                          <input
                            type="checkbox"
                            checked={confirmedCheck}
                            onChange={(e) => setConfirmedCheck(e.target.checked)}
                            className="mt-0.5"
                          />
                          <span>
                            I confirm my individual order of <strong>{personalCartCount} item(s)</strong> (₹
                            {payableTotal.toFixed(2)}) to <strong>{activeWindow.gateName}</strong> for{' '}
                            <strong>{activeWindow.windowLabel}</strong>.
                          </span>
                        </label>

                        {orderError && (
                          <div className="rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs font-semibold text-rose-800">
                            {orderError}
                          </div>
                        )}

                        <button
                          type="button"
                          disabled={!confirmedCheck || placingOrder || personalCartCount > remainingCapacity}
                          onClick={handlePlaceIndividualOrder}
                          className="w-full rounded-xl bg-[#FC8019] py-3 text-sm font-extrabold text-white shadow-md hover:bg-orange-600 transition cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
                        >
                          {placingOrder
                            ? 'Placing Individual Order...'
                            : `Place Individual Order • ₹${payableTotal.toFixed(2)}`}
                        </button>
                      </div>
                    </>
                  )}
                </div>
              )}

              {/* TAB 3: TRACK DELIVERIES */}
              {workspaceTab === 'orders' && (
                <div className="space-y-4">
                  {/* Active Student's Individual Orders */}
                  {studentOrders.length === 0 ? (
                    <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center space-y-3">
                      <Package className="h-8 w-8 text-slate-300 mx-auto" />
                      <div className="text-sm font-bold text-slate-700">
                        No individual orders yet for {activeStudent.name}
                      </div>
                      <button
                        type="button"
                        onClick={() => setWorkspaceTab('restaurants')}
                        className="rounded-xl bg-[#FC8019] px-4 py-2 text-xs font-bold text-white hover:bg-orange-600 cursor-pointer"
                      >
                        Order Food Now
                      </button>
                    </div>
                  ) : (
                    <>
                      {selectedOrderDetail && (
                        <div className="rounded-2xl border border-slate-200 bg-white p-5 space-y-4 shadow-xs">
                          <div className="flex flex-wrap items-center justify-between gap-2">
                            <div>
                              <h3 className="font-display text-base font-extrabold text-slate-900">
                                {selectedOrderDetail.restaurantName}
                              </h3>
                              <p className="text-xs text-slate-500">
                                {selectedOrderDetail.id} • ₹{selectedOrderDetail.totalPayableInr} •{' '}
                                {selectedOrderDetail.paymentMethod}
                              </p>
                            </div>
                            <span className="rounded-full bg-emerald-100 px-3 py-1 text-xs font-bold text-emerald-800">
                              {selectedOrderDetail.status}
                            </span>
                          </div>

                          {/* 5-step visual progress */}
                          <div className="grid grid-cols-5 gap-1.5">
                            {LIFECYCLE_STEPS.map((st, idx) => {
                              const done = idx <= currentStepIdx;
                              return (
                                <div key={st.key} className="text-center space-y-1">
                                  <div
                                    className={`h-2 rounded-full ${
                                      done ? 'bg-[#FC8019]' : 'bg-slate-200'
                                    }`}
                                  />
                                  <div
                                    className={`text-[10px] font-bold ${
                                      done ? 'text-slate-900' : 'text-slate-400'
                                    }`}
                                  >
                                    {st.label}
                                  </div>
                                </div>
                              );
                            })}
                          </div>

                          <div className="rounded-xl bg-slate-50 p-3 text-xs space-y-1">
                            <div>
                              <strong>Gate:</strong> {selectedOrderDetail.gateName}
                            </div>
                            <div>
                              <strong>Window:</strong> {selectedOrderDetail.windowLabel || 'ASAP'}
                            </div>
                            {selectedOrderDetail.items?.length > 0 && (
                              <div>
                                <strong>Items:</strong>{' '}
                                {selectedOrderDetail.items
                                  .map((i) => `${i.quantity}× ${i.itemName}`)
                                  .join(', ')}
                              </div>
                            )}
                            {selectedOrderDetail.batchId && (
                              <div>
                                <strong>Rider Batch:</strong>{' '}
                                <Link
                                  to={`/ops/batches/${selectedOrderDetail.batchId}`}
                                  className="font-bold text-[#FC8019] underline"
                                >
                                  {selectedOrderDetail.batchId}
                                </Link>
                              </div>
                            )}
                            {selectedOrderDetail.studentDiscountInr > 0 && (
                              <div className="font-bold text-emerald-700">
                                Coordinated Window Rebate: -₹{selectedOrderDetail.studentDiscountInr}
                              </div>
                            )}
                          </div>

                          {canModifyOrder && (
                            <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3 space-y-2 text-xs">
                              <div className="flex items-center justify-between font-bold text-slate-700">
                                <span className="inline-flex items-center gap-1">
                                  <RefreshCw className="h-3.5 w-3.5 text-[#FC8019]" /> Adjust Delivery Before Pickup
                                </span>
                                {selectedOrderDetail.deliveryMode === 'GATE_WINDOW' && (
                                  <button
                                    type="button"
                                    disabled={trackingBusy}
                                    onClick={() => handleModifyOrderWindow({ deliveryMode: 'ASAP' })}
                                    className="text-[#FC8019] font-bold hover:underline cursor-pointer"
                                  >
                                    Switch to ASAP
                                  </button>
                                )}
                              </div>
                              <div className="flex flex-wrap gap-1.5">
                                {availableSlotsForEdit
                                  .filter(
                                    (slot) =>
                                      slot.feasibleForSelection && slot.id !== selectedOrderDetail.windowId
                                  )
                                  .slice(0, 3)
                                  .map((slot) => (
                                    <button
                                      key={slot.id}
                                      type="button"
                                      disabled={trackingBusy}
                                      onClick={() =>
                                        handleModifyOrderWindow({
                                          deliveryMode: 'GATE_WINDOW',
                                          gateId: selectedOrderDetail.gateId,
                                          windowId: slot.id,
                                        })
                                      }
                                      className="rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-[11px] font-semibold hover:border-[#FC8019] cursor-pointer"
                                    >
                                      Move to {slot.label}
                                    </button>
                                  ))}
                              </div>
                              {trackingMsg && (
                                <div className="text-[11px] font-semibold text-emerald-700">{trackingMsg}</div>
                              )}
                            </div>
                          )}

                          {/* Timeline */}
                          <div className="space-y-2">
                            <div className="text-[11px] font-bold uppercase text-slate-500">
                              Live Delivery Timeline
                            </div>
                            {orderTimeline.map((t) => (
                              <div key={t.id} className="flex items-start gap-2 text-xs">
                                <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600 mt-0.5 shrink-0" />
                                <div>
                                  <div className="font-semibold text-slate-800">{t.status}</div>
                                  <div className="text-[11px] text-slate-500">{t.message}</div>
                                </div>
                              </div>
                            ))}
                          </div>
                        </div>
                      )}

                      {/* List of all orders for active student */}
                      <div className="rounded-2xl border border-slate-200 bg-white p-4 space-y-2 shadow-xs">
                        <div className="text-xs font-bold uppercase tracking-wider text-slate-500">
                          {activeStudent.name}&apos;s Orders ({studentOrders.length})
                        </div>
                        {studentOrders.map((o) => (
                          <button
                            key={o.id}
                            type="button"
                            onClick={() => setSelectedOrderId(o.id)}
                            className={`w-full text-left flex items-center justify-between rounded-xl border p-3 transition cursor-pointer ${
                              selectedOrderDetail?.id === o.id
                                ? 'border-[#FC8019] bg-orange-50/50'
                                : 'border-slate-200 hover:border-slate-300'
                            }`}
                          >
                            <div className="text-xs">
                              <div className="font-bold text-slate-900">{o.restaurantName}</div>
                              <div className="text-[11px] text-slate-500">
                                {o.gateName} • {o.windowLabel || 'ASAP'} • ₹{o.totalPayableInr}
                              </div>
                            </div>
                            <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-[10px] font-bold text-slate-700">
                              {o.status}
                            </span>
                          </button>
                        ))}
                      </div>
                    </>
                  )}

                  {/* Orders by all participants in this window */}
                  <div className="rounded-2xl border border-slate-200 bg-white p-4 space-y-2.5 shadow-xs">
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-bold uppercase tracking-wider text-slate-500">
                        All Orders in This Gate Window ({(activeWindow.orders || []).length})
                      </span>
                      <span className="text-[11px] font-semibold text-slate-500">
                        {activeWindow.currentItemCount}/{activeWindow.maxItemCapacity || 15} items
                      </span>
                    </div>
                    {(activeWindow.orders || []).length === 0 ? (
                      <p className="text-xs text-slate-500">No individual orders placed in this window yet.</p>
                    ) : (
                      <div className="space-y-2">
                        {activeWindow.orders.map((wo) => (
                          <div
                            key={wo.id}
                            className="flex items-center justify-between gap-2 rounded-xl bg-slate-50 px-3 py-2 text-xs"
                          >
                            <div className="min-w-0">
                              <div className="font-bold text-slate-900 truncate">
                                {wo.studentName} • {wo.restaurantName}
                              </div>
                              <div className="text-[11px] text-slate-500">
                                {wo.itemCount} item{wo.itemCount > 1 ? 's' : ''} • ₹{wo.totalPayableInr}
                              </div>
                            </div>
                            <span className="rounded-full bg-orange-100 px-2 py-0.5 text-[10px] font-bold text-orange-800 shrink-0">
                              {wo.status}
                            </span>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>

                  {/* Live Gate Alerts */}
                  {studentNotifs.length > 0 && (
                    <div className="space-y-2">
                      <div className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                        <Bell className="h-3.5 w-3.5 text-[#FC8019]" /> Gate Delivery Alerts
                      </div>
                      {studentNotifs.slice(0, 4).map((n) => (
                        <div
                          key={n.id}
                          className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs"
                        >
                          <div className="font-bold text-emerald-900">{n.title}</div>
                          <div className="text-[11px] text-emerald-800 mt-0.5">{n.message}</div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}

              {/* TAB 4 (Mobile): SEPARATE WINDOW GROUP CHAT */}
              {workspaceTab === 'chat' && (
                <div className={embedded ? '' : 'lg:hidden'}>
                  <WindowChatPanel
                    windowData={activeWindow}
                    messages={chatMessages}
                    activeStudent={activeStudent}
                    onSend={handleSendChat}
                    busy={chatBusy}
                    compact={embedded}
                  />
                </div>
              )}

              {/* Sticky Bottom Cart Bar */}
              {personalCartCount > 0 && workspaceTab !== 'cart' && (
                <div className="sticky bottom-3 z-20">
                  <button
                    type="button"
                    onClick={() => setWorkspaceTab('cart')}
                    className="flex w-full items-center justify-between rounded-2xl bg-[#FC8019] px-5 py-3.5 text-white shadow-xl hover:bg-orange-600 transition cursor-pointer"
                  >
                    <div className="text-left text-xs">
                      <div className="font-extrabold">
                        {personalCartCount} item{personalCartCount > 1 ? 's' : ''} • ₹
                        {personalCartTotal.toFixed(0)}
                      </div>
                      <div className="text-[11px] text-orange-100">
                        {cart.restaurant?.name}
                        {cart.secondRestaurant ? ` + ${cart.secondRestaurant.name}` : ''}
                      </div>
                    </div>
                    <span className="inline-flex items-center gap-1 text-xs font-extrabold">
                      View Personal Cart <ChevronRight className="h-4 w-4" />
                    </span>
                  </button>
                </div>
              )}
            </div>

            {/* Desktop Always-Open Separate Group Chat Panel */}
            {!embedded && <div className="hidden lg:block">
              <WindowChatPanel
                windowData={activeWindow}
                messages={chatMessages}
                activeStudent={activeStudent}
                onSend={handleSendChat}
                busy={chatBusy}
                compact={embedded}
              />
            </div>}
          </div>
        </div>
      )}
    </div>
  );
}
