import React, { useEffect, useState, useCallback } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  CheckCircle2,
  Clock,
  MapPin,
  ShieldCheck,
  Sparkles,
  Zap,
  Bell,
  ChevronRight,
  Plus,
  Minus,
  RefreshCw,
} from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';
import { useLivePolling } from '../hooks/useLivePolling';
import MobileShell from '../layouts/StudentMobileLayout';

const LIFECYCLE_STEPS = [
  { key: 'PLACED', label: 'Placed' },
  { key: 'BATCH_ASSIGNED', label: 'Slot Locked' },
  { key: 'PICKUP_IN_PROGRESS', label: 'Picked Up' },
  { key: 'AT_CAMPUS_GATE', label: 'At Gate' },
  { key: 'DELIVERED', label: 'Delivered' },
];

export function CartCheckoutPage() {
  const { cart, setCart, updateCartQty, gates } = useApp();
  const [coupons, setCoupons] = useState([]);
  const [windowInfo, setWindowInfo] = useState(null);
  const navigate = useNavigate();

  useEffect(() => {
    if (cart.restaurant?.id) {
      api.mcpCoupons(cart.restaurant.id).then((r) => setCoupons(r.coupons || [])).catch(() => {});
    }
    if (cart.deliveryMode === 'GATE_WINDOW') {
      api
        .getWindows(cart.gateId, cart.restaurant?.id || '')
        .then((rows) => setWindowInfo((rows || []).find((w) => w.id === cart.windowId) || null))
        .catch(() => {});
    }
  }, [cart.restaurant?.id, cart.gateId, cart.windowId, cart.deliveryMode]);

  const primaryTotal = cart.items.reduce((s, i) => s + i.unitPriceInr * i.quantity, 0);
  const secondTotal = (cart.secondItems || []).reduce((s, i) => s + i.unitPriceInr * i.quantity, 0);
  const itemTotal = primaryTotal + secondTotal;
  const taxes = Math.round(itemTotal * 0.05 * 100) / 100;
  const isGateWindow = cart.deliveryMode === 'GATE_WINDOW';
  const baseFee = cart.secondRestaurant && !isGateWindow ? 90 : 45;
  const coordinationEligible = Boolean(windowInfo?.coordinationEligible);
  const conditionalDiscount = isGateWindow && coordinationEligible ? windowInfo?.potentialDiscountInr || 4 : 0;
  const couponBonus = cart.couponDiscount || 0;
  const selectedGate = gates.find((g) => g.id === cart.gateId);
  const estTotal = Math.max(0, itemTotal + taxes + baseFee - couponBonus);

  return (
    <MobileShell
      title="Cart & Checkout"
      subtitle={
        cart.secondRestaurant
          ? `${cart.restaurant?.name} + ${cart.secondRestaurant.name}`
          : cart.restaurant?.name || 'Empty Cart'
      }
      backTo="/student/restaurants"
    >
      {cart.items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center space-y-3">
          <p className="text-sm font-semibold text-slate-700">Your cart is empty</p>
          <Link to="/student/restaurants" className="inline-block rounded-xl bg-[#FC8019] px-4 py-2 text-xs font-bold text-white">
            Browse Restaurants
          </Link>
        </div>
      ) : (
        <>
          <div className="rounded-2xl border border-slate-200 bg-white p-3.5 space-y-3">
            <div className="flex items-center justify-between text-[11px] font-bold text-slate-500">
              <span>CART 1 • {cart.restaurant?.name}</span>
              <span className="rounded bg-slate-100 px-2 py-0.5 text-[10px]">Sample / Swiggy Cart</span>
            </div>
            {cart.items.map((item) => (
              <div key={item.menuItemId} className="flex items-center justify-between gap-2 text-xs">
                <div className="flex-1">
                  <div className="font-bold text-slate-900">{item.itemName}</div>
                  <div className="text-slate-500">₹{item.unitPriceInr} each</div>
                </div>
                <div className="flex items-center gap-2 rounded-lg border border-slate-200 px-2 py-1">
                  <button
                    onClick={() => updateCartQty(item.menuItemId, -1)}
                    aria-label={`Remove one ${item.itemName}`}
                    className="cursor-pointer"
                  >
                    <Minus className="h-3 w-3" />
                  </button>
                  <span className="font-bold">{item.quantity}</span>
                  <button
                    onClick={() => updateCartQty(item.menuItemId, 1)}
                    aria-label={`Add one ${item.itemName}`}
                    className="cursor-pointer"
                  >
                    <Plus className="h-3 w-3" />
                  </button>
                </div>
                <div className="w-14 text-right font-bold">₹{item.unitPriceInr * item.quantity}</div>
              </div>
            ))}

            {cart.secondRestaurant && (cart.secondItems || []).length > 0 ? (
              <div className="border-t border-dashed border-emerald-200 pt-3 space-y-2">
                <div className="flex items-center justify-between text-[11px] font-bold text-emerald-800">
                  <span>CART 2 • {cart.secondRestaurant.name}</span>
                  <span className="rounded-full bg-emerald-100 px-2 py-0.5 text-[10px]">
                    No separate delivery fee: same window
                  </span>
                </div>
                {cart.secondItems.map((item) => (
                  <div key={item.menuItemId} className="flex items-center justify-between gap-2 text-xs">
                    <div className="flex-1">
                      <div className="font-bold text-slate-900">{item.itemName}</div>
                      <div className="text-slate-500">₹{item.unitPriceInr} each</div>
                    </div>
                    <div className="flex items-center gap-2 rounded-lg border border-slate-200 px-2 py-1">
                      <button
                        onClick={() => updateCartQty(item.menuItemId, -1)}
                        aria-label={`Remove one ${item.itemName}`}
                        className="cursor-pointer"
                      >
                        <Minus className="h-3 w-3" />
                      </button>
                      <span className="font-bold">{item.quantity}</span>
                      <button
                        onClick={() => updateCartQty(item.menuItemId, 1)}
                        aria-label={`Add one ${item.itemName}`}
                        className="cursor-pointer"
                      >
                        <Plus className="h-3 w-3" />
                      </button>
                    </div>
                    <div className="w-14 text-right font-bold">₹{item.unitPriceInr * item.quantity}</div>
                  </div>
                ))}
              </div>
            ) : (
              <Link
                to="/student/restaurants"
                className="block rounded-xl border border-dashed border-emerald-300 bg-emerald-50/50 p-2.5 text-center text-[11px] font-bold text-emerald-800 hover:bg-emerald-50"
              >
                + Add a 2nd nearby restaurant to the same delivery (proposed)
              </Link>
            )}
          </div>

          {/* Delivery Window Selection Card */}
          <div className="rounded-2xl border border-slate-200 bg-white p-3.5 space-y-2.5">
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold text-slate-900">Delivery Window Preference</span>
              <Link to="/student/delivery-mode" className="text-xs font-bold text-[#FC8019]">
                Change
              </Link>
            </div>
            <div
              className={`rounded-xl p-2.5 text-xs ${
                isGateWindow ? 'bg-emerald-50 border border-emerald-200 text-emerald-900' : 'bg-slate-100 text-slate-800'
              }`}
            >
              <div className="font-bold">
                {isGateWindow ? 'Customer-Controlled Delivery Window' : 'Standard ASAP Delivery'}
              </div>
              {isGateWindow && (
                <div className="text-[11px] mt-0.5 space-y-0.5">
                  <div>
                    {selectedGate?.name || cart.gateId} • <strong>{cart.windowLabel}</strong>
                  </div>
                  <div className="text-emerald-800">
                    {coordinationEligible
                      ? `Compatible demand detected (${windowInfo.compatibleActiveOrders} active) • ${windowInfo.confidence} confidence`
                      : 'Independent promise protected — coordinated only if compatible orders join.'}
                  </div>
                </div>
              )}
            </div>
            {isGateWindow && (
              <div className="grid grid-cols-2 gap-2 text-[11px]">
                <Link to="/student/gate" className="rounded-lg border border-slate-200 p-2 font-semibold hover:border-[#FC8019]">
                  📍 Change Gate
                </Link>
                <Link to="/student/window" className="rounded-lg border border-slate-200 p-2 font-semibold hover:border-[#FC8019]">
                  🕒 Change Slot
                </Link>
              </div>
            )}
          </div>

          {/* Optional Coupons Selector */}
          {coupons.length > 0 && (
            <div className="rounded-2xl border border-slate-200 bg-white p-3.5 space-y-2 text-xs">
              <div className="font-bold text-slate-900">Available Offers</div>
              {coupons.map((c, idx) => {
                const couponCode = c.code || c.id || `COUPON-${idx}`;
                const applied = cart.couponCode === couponCode;
                return (
                  <button
                    key={couponCode}
                    type="button"
                    onClick={() =>
                      setCart((prev) => ({
                        ...prev,
                        couponCode: applied ? '' : couponCode,
                        couponDiscount: applied ? 0 : c.discountInr || 10,
                      }))
                    }
                    className={`w-full text-left rounded-xl border p-2.5 flex items-center justify-between cursor-pointer ${
                      applied ? 'border-emerald-500 bg-emerald-50' : 'border-slate-200 hover:border-[#FC8019]'
                    }`}
                  >
                    <div>
                      <div className="font-bold text-slate-900">{c.title || couponCode}</div>
                      <div className="text-[11px] text-slate-500">{c.description}</div>
                    </div>
                    <span className="text-[11px] font-bold text-[#FC8019]">{applied ? 'Applied ✓' : 'Apply'}</span>
                  </button>
                );
              })}
            </div>
          )}

          {/* Bill Breakdown — Transparent Base Fee */}
          <div className="rounded-2xl border border-slate-200 bg-white p-3.5 space-y-2 text-xs">
            <div className="font-bold text-slate-900">Bill Details</div>
            <div className="flex justify-between text-slate-600">
              <span>Item Total</span>
              <span>₹{itemTotal.toFixed(2)}</span>
            </div>
            <div className="flex justify-between text-slate-600">
              <span>Delivery Fee (Base Solo Rate)</span>
              <span>₹{baseFee.toFixed(2)}</span>
            </div>
            {isGateWindow && (
              <div className="flex justify-between text-emerald-700 font-medium">
                <span>Coordination Rebate (applied only once batched)</span>
                <span>{conditionalDiscount > 0 ? `Up to -₹${conditionalDiscount.toFixed(2)}` : 'Pending match'}</span>
              </div>
            )}
            {couponBonus > 0 && (
              <div className="flex justify-between text-emerald-700 font-semibold">
                <span>Coupon ({cart.couponCode})</span>
                <span>-₹{couponBonus.toFixed(2)}</span>
              </div>
            )}
            <div className="flex justify-between text-slate-600">
              <span>GST & Restaurant Charges (5%)</span>
              <span>₹{taxes.toFixed(2)}</span>
            </div>
            <div className="border-t border-slate-200 pt-2 flex justify-between text-sm font-extrabold text-slate-900">
              <span>Payable Now</span>
              <span>₹{estTotal.toFixed(2)}</span>
            </div>
            <p className="text-[10px] text-slate-500">
              Choose a convenient delivery window. Your order may be coordinated with compatible deliveries, helping improve delivery efficiency.
            </p>
          </div>

          <button
            onClick={() => navigate('/student/confirm')}
            className="w-full rounded-xl bg-[#FC8019] py-3 text-xs font-extrabold text-white shadow-md hover:bg-orange-600 transition cursor-pointer"
          >
            Review Order & Confirm →
          </button>
        </>
      )}
    </MobileShell>
  );
}

export function DeliveryModePage() {
  const { cart, setCart } = useApp();
  const navigate = useNavigate();

  const selectMode = (mode) => {
    setCart((prev) => ({ ...prev, deliveryMode: mode }));
    navigate(mode === 'GATE_WINDOW' ? '/student/gate' : '/student/confirm');
  };

  return (
    <MobileShell title="Choose Delivery Mode" subtitle="Flexible Window vs ASAP" backTo="/student/cart">
      <div className="space-y-3">
        <div className="rounded-xl bg-slate-900 p-3 text-[11px] text-slate-200">
          Choose a convenient delivery window. Your order may be coordinated with compatible deliveries, helping improve delivery efficiency.
        </div>

        <button
          onClick={() => selectMode('GATE_WINDOW')}
          className={`w-full text-left rounded-2xl border-2 p-4 space-y-2 transition cursor-pointer ${
            cart.deliveryMode === 'GATE_WINDOW' ? 'border-emerald-500 bg-emerald-50/50' : 'border-slate-200 bg-white'
          }`}
        >
          <div className="flex items-center justify-between">
            <span className="inline-flex items-center gap-1.5 font-display text-sm font-extrabold text-slate-900">
              <Sparkles className="h-4 w-4 text-emerald-600" />
              Gate Windows (15-Min Slot)
            </span>
            <span className="rounded-full bg-emerald-600 px-2.5 py-0.5 text-[10px] font-bold text-white">
              Predictable Slot
            </span>
          </div>
          <p className="text-xs text-slate-600">
            Select your campus gate and preferred 15-min arrival window. Receive a walk-down alert before arrival; if compatible orders match, a ₹4 fee credit applies.
          </p>
          <div className="text-[11px] font-semibold text-emerald-800">
            Fee: ₹45 solo protected · ₹41 if coordinated by optimizer
          </div>
        </button>

        <button
          onClick={() => selectMode('ASAP')}
          className={`w-full text-left rounded-2xl border-2 p-4 space-y-2 transition cursor-pointer ${
            cart.deliveryMode === 'ASAP' ? 'border-[#FC8019] bg-orange-50/40' : 'border-slate-200 bg-white'
          }`}
        >
          <div className="flex items-center justify-between">
            <span className="inline-flex items-center gap-1.5 font-display text-sm font-extrabold text-slate-900">
              <Zap className="h-4 w-4 text-[#FC8019]" />
              Standard ASAP Delivery
            </span>
            <span className="rounded-full bg-slate-200 px-2.5 py-0.5 text-[10px] font-bold text-slate-700">
              ₹45 Fee
            </span>
          </div>
          <p className="text-xs text-slate-600">
            Immediate dispatch as soon as the kitchen finishes preparing. Arrival varies with road traffic and existing batch queues.
          </p>
        </button>
      </div>
    </MobileShell>
  );
}

export function GateSelectionPage() {
  const { gates, restrictions, cart, setCart } = useApp();
  const navigate = useNavigate();

  return (
    <MobileShell title="Select Collection Gate" subtitle="Designated Perimeter Bays" backTo="/student/delivery-mode">
      {gates.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-xs text-slate-500">
          Loading campus collection gates...
        </div>
      ) : (
        <div className="space-y-2.5">
          {gates.map((g) => {
            const selected = cart.gateId === g.id;
            const restr = restrictions.find((r) => r.gateId === g.id);
            return (
              <button
                key={g.id}
                onClick={() => {
                  setCart((prev) => ({ ...prev, gateId: g.id, deliveryMode: 'GATE_WINDOW' }));
                  navigate('/student/window');
                }}
                className={`w-full text-left rounded-2xl border-2 p-3.5 space-y-1 transition cursor-pointer ${
                  selected ? 'border-[#FC8019] bg-orange-50/50' : 'border-slate-200 bg-white'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="font-display text-sm font-bold text-slate-900 flex items-center gap-1.5">
                    <MapPin className="h-4 w-4 text-[#FC8019]" /> {g.name}
                  </span>
                  <ChevronRight className="h-4 w-4 text-slate-400" />
                </div>
                <p className="text-[11px] text-slate-600">{g.pickupInstructions}</p>
                {restr && (
                  <p className="text-[10px] font-semibold text-amber-700 bg-amber-50 rounded px-2 py-1 mt-1">
                    ⏰ {restr.description}
                  </p>
                )}
              </button>
            );
          })}
        </div>
      )}
    </MobileShell>
  );
}

export function WindowSelectionPage() {
  const { cart, setCart } = useApp();
  const [windows, setWindows] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const navigate = useNavigate();

  useEffect(() => {
    setLoading(true);
    setError('');
    api
      .getWindows(cart.gateId, cart.restaurant?.id || '')
      .then((res) => setWindows(res || []))
      .catch((e) => setError(e.message || 'Could not load windows'))
      .finally(() => setLoading(false));
  }, [cart.gateId, cart.restaurant?.id]);

  return (
    <MobileShell title="Select 15-Min Delivery Window" subtitle="Live Eligibility & Fulfilment Confidence" backTo="/student/gate">
      <div className="rounded-xl bg-orange-50 border border-orange-200 px-3 py-2 text-[11px] text-orange-950 space-y-1">
        <div className="font-bold">Why choose a 15-min slot over ASAP?</div>
        <div>Align pickup with class/lab breaks or hostel curfews, avoid ad-hoc gate waits via T-7m walk-down sync, and qualify for a conditional ₹4 rebate when batched (modifiable until pickup).</div>
      </div>

      {error && (
        <div className="rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700 font-semibold">{error}</div>
      )}

      {loading ? (
        <div className="py-12 text-center text-xs text-slate-500">Checking feasible delivery windows...</div>
      ) : windows.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-xs text-slate-500">
          No delivery windows found for this gate.
        </div>
      ) : (
        <div className="space-y-2.5">
          {windows.map((w) => {
            const selected = cart.windowId === w.id;
            const badgeColor =
              w.confidence === 'HIGH'
                ? 'bg-emerald-100 text-emerald-800'
                : w.confidence === 'MODERATE'
                ? 'bg-amber-100 text-amber-800'
                : 'bg-slate-200 text-slate-600';
            return (
              <button
                key={w.id}
                disabled={!w.feasibleForSelection}
                onClick={() => {
                  setCart((prev) => ({
                    ...prev,
                    windowId: w.id,
                    windowLabel: w.label,
                    deliveryMode: 'GATE_WINDOW',
                  }));
                  navigate('/student/cart');
                }}
                className={`w-full text-left rounded-2xl border-2 p-3.5 space-y-1.5 transition ${
                  !w.feasibleForSelection
                    ? 'border-slate-200 bg-slate-100 opacity-60 cursor-not-allowed'
                    : selected
                    ? 'border-emerald-500 bg-emerald-50/50 cursor-pointer'
                    : 'border-slate-200 bg-white hover:border-[#FC8019] cursor-pointer'
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="font-display text-sm font-bold text-slate-900 flex items-center gap-1.5">
                    <Clock className="h-4 w-4 text-[#FC8019]" /> {w.label}
                  </span>
                  <div className="flex items-center gap-1">
                    {w.recommended && (
                      <span className="rounded-full bg-[#FC8019] px-2 py-0.5 text-[10px] font-bold text-white">
                        Smart Pick
                      </span>
                    )}
                    <span className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${badgeColor}`}>
                      {w.feasibleForSelection ? `${w.confidence} conf.` : 'Closed'}
                    </span>
                  </div>
                </div>
                <div className="flex items-center justify-between text-[11px] text-slate-600">
                  <span>
                    Demand: <strong>{w.demandLevel || 'OPEN'}</strong> ({w.bookedOrders}/{w.maxOrders})
                  </span>
                  <span>
                    {w.feasibleForSelection
                      ? w.coordinationEligible
                        ? `Coordination likely (₹${w.potentialDiscountInr} rebate if batched)`
                        : `Est. prep+travel ~${w.estimatedReadyArrivalMinutes}m`
                      : 'Insufficient prep/travel time'}
                  </span>
                </div>
              </button>
            );
          })}
        </div>
      )}
    </MobileShell>
  );
}

export function OrderConfirmPage() {
  const { activeStudent, cart, setCart, clearCart, gates, mcpStatus, triggerRefresh } = useApp();
  const [confirmedCheck, setConfirmedCheck] = useState(false);
  const [useLiveMcp, setUseLiveMcp] = useState(false);
  const [mcpAddresses, setMcpAddresses] = useState([]);
  const [paymentMethod, setPaymentMethod] = useState(cart.paymentMethod || 'UPI');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const navigate = useNavigate();

  useEffect(() => {
    if (useLiveMcp && mcpStatus.connected) {
      api.mcpAddresses().then((r) => setMcpAddresses(r.addresses || [])).catch(() => {});
    }
  }, [useLiveMcp, mcpStatus.connected]);

  const primaryTotal = cart.items.reduce((s, i) => s + i.unitPriceInr * i.quantity, 0);
  const secondTotal = (cart.secondItems || []).reduce((s, i) => s + i.unitPriceInr * i.quantity, 0);
  const itemTotal = primaryTotal + secondTotal;
  const taxes = Math.round(itemTotal * 0.05 * 100) / 100;
  const baseFee = cart.secondRestaurant && cart.deliveryMode !== 'GATE_WINDOW' ? 90 : 45;
  const total = Math.max(0, itemTotal + taxes + baseFee - (cart.couponDiscount || 0));
  const gateName = gates.find((g) => g.id === cart.gateId)?.name || cart.gateId;

  const handlePlace = async () => {
    setError('');
    setSubmitting(true);
    try {
      const ts = Date.now();
      const order = await api.placeOrder({
        clientRequestId: `UI-${activeStudent.id}-${ts}`,
        studentId: activeStudent.id,
        studentName: activeStudent.name,
        restaurantId: cart.restaurant.id,
        restaurantName: cart.restaurant.name,
        prepTimeMinutes: cart.restaurant.avgPrepMinutes || 15,
        deliveryMode: cart.deliveryMode,
        gateId: cart.gateId,
        windowId: cart.windowId,
        paymentMethod,
        userConfirmed: confirmedCheck,
        useLiveSwiggyMcp: useLiveMcp,
        swiggyAddressId: cart.swiggyAddressId,
        autoOptimize: true,
        items: cart.items,
      });
      if (cart.secondRestaurant && (cart.secondItems || []).length > 0) {
        await api.placeOrder({
          clientRequestId: `UI-${activeStudent.id}-${ts}-R2`,
          studentId: activeStudent.id,
          studentName: activeStudent.name,
          restaurantId: cart.secondRestaurant.id,
          restaurantName: cart.secondRestaurant.name,
          prepTimeMinutes: cart.secondRestaurant.avgPrepMinutes || 15,
          deliveryMode: cart.deliveryMode,
          gateId: cart.gateId,
          windowId: cart.windowId,
          paymentMethod,
          userConfirmed: confirmedCheck,
          useLiveSwiggyMcp: false,
          autoOptimize: true,
          items: cart.secondItems,
        });
      }
      clearCart();
      triggerRefresh();
      navigate(`/student/orders/${order.id}`);
    } catch (e) {
      setError(e.message);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <MobileShell title="Final Order Review" subtitle="Explicit Confirmation Required" backTo="/student/cart">
      {!cart.restaurant ? (
        <div className="text-center text-xs text-slate-500 py-8">No items to confirm.</div>
      ) : (
        <div className="space-y-3">
          <div className="rounded-2xl border border-slate-200 bg-white p-3.5 space-y-2 text-xs">
            <div className="font-bold text-slate-900">{cart.restaurant.name}</div>
            {cart.items.map((i) => (
              <div key={i.menuItemId} className="flex justify-between text-slate-600">
                <span>
                  {i.quantity} × {i.itemName}
                </span>
                <span>₹{i.quantity * i.unitPriceInr}</span>
              </div>
            ))}
            {cart.secondRestaurant && (cart.secondItems || []).length > 0 && (
              <div className="border-t border-dashed border-emerald-200 pt-2 space-y-1">
                <div className="font-bold text-emerald-800">
                  + {cart.secondRestaurant.name} (same delivery, proposed)
                </div>
                {cart.secondItems.map((i) => (
                  <div key={i.menuItemId} className="flex justify-between text-slate-600">
                    <span>
                      {i.quantity} × {i.itemName}
                    </span>
                    <span>₹{i.quantity * i.unitPriceInr}</span>
                  </div>
                ))}
              </div>
            )}
            <div className="border-t border-slate-200 pt-2 space-y-1">
              <div className="flex justify-between">
                <span>Delivery Mode</span>
                <strong>{cart.deliveryMode === 'GATE_WINDOW' ? 'Flexible Gate Window' : 'ASAP'}</strong>
              </div>
              <div className="flex justify-between">
                <span>Destination</span>
                <strong>{gateName}</strong>
              </div>
              {cart.deliveryMode === 'GATE_WINDOW' && (
                <div className="flex justify-between">
                  <span>Selected Window</span>
                  <strong>{cart.windowLabel}</strong>
                </div>
              )}
              <div className="flex justify-between">
                <span>Base Delivery Fee</span>
                <span>₹{baseFee.toFixed(2)}</span>
              </div>
              <div className="flex justify-between text-sm font-extrabold text-slate-900 pt-1">
                <span>Total Payable</span>
                <span>₹{total.toFixed(2)}</span>
              </div>
            </div>
          </div>

          <div className="rounded-2xl border border-slate-200 bg-white p-3.5 space-y-2 text-xs">
            <label htmlFor="confirm-payment-method" className="font-bold text-slate-900 block">
              Payment & Execution Mode
            </label>
            <select
              id="confirm-payment-method"
              value={paymentMethod}
              onChange={(e) => setPaymentMethod(e.target.value)}
              className="w-full rounded-lg border border-slate-200 p-2 text-xs font-semibold"
            >
              <option value="UPI">UPI (Simulated in Demo)</option>
              <option value="Cash">Cash on Delivery (COD)</option>
            </select>

            {mcpStatus.liveOrdersEnabled ? (
              <label className="flex items-start gap-2 pt-1 text-[11px] text-slate-600">
                <input
                  type="checkbox"
                  checked={useLiveMcp}
                  disabled={!mcpStatus.connected}
                  onChange={(e) => setUseLiveMcp(e.target.checked)}
                  className="mt-0.5"
                />
                <span>
                  Also submit real order via Swiggy Food MCP (`place_food_order`)
                  {!mcpStatus.connected && ' (Disabled: connect OAuth 2.1 token in Swiggy MCP tab first)'}
                </span>
              </label>
            ) : (
              <p className="pt-1 text-[11px] text-slate-500">Dry run: this prototype never places a real Swiggy order.</p>
            )}

            {useLiveMcp && mcpAddresses.length > 0 && (
              <div>
                <label htmlFor="mcp-address-select" className="block text-[11px] font-semibold text-slate-700 mb-1">
                  Swiggy Delivery Address
                </label>
                <select
                  id="mcp-address-select"
                  value={cart.swiggyAddressId}
                  onChange={(e) => setCart((p) => ({ ...p, swiggyAddressId: e.target.value }))}
                  className="w-full rounded-lg border border-slate-200 p-2 text-xs"
                >
                  <option value="">Select saved Swiggy address...</option>
                  {mcpAddresses.map((a) => (
                    <option key={a.id} value={a.id}>
                      {a.label || a.addressLine || a.id}
                    </option>
                  ))}
                </select>
              </div>
            )}
          </div>

          <label className="flex items-start gap-2 rounded-xl border border-orange-200 bg-orange-50 p-3 text-xs text-orange-950 cursor-pointer">
            <input
              type="checkbox"
              checked={confirmedCheck}
              onChange={(e) => setConfirmedCheck(e.target.checked)}
              className="mt-0.5"
            />
            <span>
              I confirm the items, ₹{total.toFixed(2)} total, and delivery to <strong>{gateName}</strong>.
              (Orders are never placed without explicit confirmation.)
            </span>
          </label>

          {error && (
            <div className="rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700 font-semibold">
              {error}
            </div>
          )}

          <button
            disabled={!confirmedCheck || submitting}
            onClick={handlePlace}
            className="w-full rounded-xl bg-emerald-600 py-3 text-xs font-extrabold text-white shadow-md hover:bg-emerald-700 disabled:opacity-40 cursor-pointer"
          >
            {submitting ? 'Placing & Optimizing...' : 'Confirm & Place Order'}
          </button>
        </div>
      )}
    </MobileShell>
  );
}

export function OrderTrackingPage() {
  const { id } = useParams();
  const { activeStudent, notifications, gates, triggerRefresh } = useApp();
  const [orders, setOrders] = useState([]);
  const [selectedOrder, setSelectedOrder] = useState(null);
  const [timeline, setTimeline] = useState([]);
  const [availableWindows, setAvailableWindows] = useState([]);
  const [loading, setLoading] = useState(true);
  const [actionBusy, setActionBusy] = useState(false);
  const [actionMsg, setActionMsg] = useState('');

  const refreshTracking = useCallback(async () => {
    try {
      const oList = await api.getOrders(activeStudent.id);
      setOrders(oList || []);
      const targetId = id || oList?.[0]?.id;
      if (targetId) {
        const res = await api.getOrder(targetId);
        setSelectedOrder(res.order);
        setTimeline(res.timeline || []);
        if (res.order?.gateId) {
          const wins = await api.getWindows(res.order.gateId, res.order.restaurantId || '');
          setAvailableWindows(wins || []);
        }
      } else {
        setSelectedOrder(null);
        setTimeline([]);
      }
    } catch {
      // keep existing view on transient poll error
    } finally {
      setLoading(false);
    }
  }, [id, activeStudent.id]);

  useEffect(() => {
    setLoading(true);
    refreshTracking();
  }, [refreshTracking]);

  useLivePolling(refreshTracking, 2200, true);

  const handleModifyWindow = async (payload) => {
    if (!selectedOrder) return;
    setActionBusy(true);
    setActionMsg('');
    try {
      await api.modifyOrderWindow(selectedOrder.id, payload);
      await refreshTracking();
      triggerRefresh();
      setActionMsg(
        payload.deliveryMode === 'ASAP'
          ? 'Switched to Standard ASAP Delivery.'
          : 'Updated delivery window & re-ran optimizer.'
      );
    } catch (e) {
      setActionMsg(`Notice: ${e.message}`);
    } finally {
      setActionBusy(false);
    }
  };

  const studentNotifs = notifications.filter((n) => n.studentId === activeStudent.id);
  const canModify =
    selectedOrder &&
    selectedOrder.status !== 'PICKUP_IN_PROGRESS' &&
    selectedOrder.status !== 'AT_CAMPUS_GATE' &&
    selectedOrder.status !== 'DELIVERED';
  const currentStepIdx = selectedOrder
    ? Math.max(0, LIFECYCLE_STEPS.findIndex((s) => s.key === selectedOrder.status))
    : 0;

  return (
    <MobileShell title="Order Tracking & Alerts" subtitle={`${activeStudent.name}'s Live Status`} backTo="/student">
      {loading ? (
        <div className="py-12 text-center text-xs text-slate-500">Loading live tracking...</div>
      ) : !selectedOrder ? (
        <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center space-y-2">
          <p className="text-xs font-semibold text-slate-600">No active orders for {activeStudent.name}.</p>
          <Link to="/student/restaurants" className="inline-block rounded-xl bg-[#FC8019] px-4 py-2 text-xs font-bold text-white">
            Order Food
          </Link>
        </div>
      ) : (
        <div className="space-y-3">
          <div className="rounded-2xl border border-slate-200 bg-white p-4 space-y-3">
            <div className="flex items-center justify-between gap-2">
              <div>
                <div className="text-xs font-extrabold text-slate-900">{selectedOrder.restaurantName}</div>
                <div className="text-[11px] text-slate-500">
                  {selectedOrder.id} • {selectedOrder.dataSource}
                </div>
              </div>
              <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-[10px] font-bold text-emerald-800">
                {selectedOrder.status}
              </span>
            </div>

            {/* Visual Lifecycle Progress */}
            <div className="grid grid-cols-5 gap-1 pt-1">
              {LIFECYCLE_STEPS.map((st, idx) => {
                const done = idx <= currentStepIdx;
                return (
                  <div key={st.key} className="text-center space-y-1">
                    <div className={`h-1.5 rounded-full ${done ? 'bg-emerald-500' : 'bg-slate-200'}`} />
                    <div className={`text-[9px] font-bold ${done ? 'text-emerald-800' : 'text-slate-400'}`}>
                      {st.label}
                    </div>
                  </div>
                );
              })}
            </div>

            <div className="rounded-xl bg-slate-50 p-3 text-xs space-y-1">
              <div>
                <strong>Gate:</strong> {selectedOrder.gateName || gates[0]?.name}
              </div>
              <div>
                <strong>Window:</strong> {selectedOrder.windowLabel || 'ASAP'}
              </div>
              {selectedOrder.batchId && (
                <div>
                  <strong>Coordination:</strong>{' '}
                  <Link to={`/ops/batches/${selectedOrder.batchId}`} className="text-[#FC8019] font-bold underline">
                    {selectedOrder.batchId}
                  </Link>
                </div>
              )}
              {selectedOrder.studentDiscountInr > 0 && (
                <div className="text-emerald-700 font-bold">
                  Coordinated Savings Applied: -₹{selectedOrder.studentDiscountInr} rebate
                </div>
              )}
              {selectedOrder.splitReason && (
                <div className="text-blue-800 text-[11px] mt-1 bg-blue-50 p-2 rounded-lg">
                  <strong>Fulfilment Note:</strong> {selectedOrder.splitReason}
                </div>
              )}
            </div>

            {/* Window Modification / ASAP Fallback */}
            {canModify && (
              <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-2.5 space-y-2 text-[11px]">
                <div className="flex items-center justify-between font-bold text-slate-700">
                  <span className="flex items-center gap-1">
                    <RefreshCw className="h-3 w-3 text-[#FC8019]" /> Adjust Window Before Pickup
                  </span>
                  {selectedOrder.deliveryMode === 'GATE_WINDOW' && (
                    <button
                      disabled={actionBusy}
                      onClick={() => handleModifyWindow({ deliveryMode: 'ASAP' })}
                      className="text-[#FC8019] font-bold hover:underline cursor-pointer"
                    >
                      Switch to ASAP
                    </button>
                  )}
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {availableWindows
                    .filter((w) => w.feasibleForSelection && w.id !== selectedOrder.windowId)
                    .slice(0, 3)
                    .map((w) => (
                      <button
                        key={w.id}
                        disabled={actionBusy}
                        onClick={() =>
                          handleModifyWindow({
                            deliveryMode: 'GATE_WINDOW',
                            gateId: selectedOrder.gateId,
                            windowId: w.id,
                          })
                        }
                        className="rounded-lg border border-slate-200 bg-white px-2 py-1 text-[10px] font-semibold hover:border-[#FC8019] cursor-pointer"
                      >
                        Move to {w.label}
                      </button>
                    ))}
                </div>
                {actionMsg && <div className="text-[11px] font-semibold text-emerald-700">{actionMsg}</div>}
              </div>
            )}

            <div className="space-y-2 pt-1">
              <div className="text-[11px] font-bold uppercase text-slate-500">Order Timeline</div>
              {timeline.map((t) => (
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
        </div>
      )}

      {studentNotifs.length > 0 && (
        <div className="space-y-2">
          <div className="text-[11px] font-bold uppercase text-slate-500 flex items-center gap-1">
            <Bell className="h-3.5 w-3.5 text-[#FC8019]" /> Customer Alerts (Simulated)
          </div>
          {studentNotifs.map((n) => (
            <div key={n.id} className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs">
              <div className="font-bold text-emerald-900">{n.title}</div>
              <div className="text-[11px] text-emerald-800 mt-0.5">{n.message}</div>
            </div>
          ))}
        </div>
      )}

      {orders.length > 1 && (
        <div className="space-y-2">
          <div className="text-[11px] font-bold uppercase text-slate-500">All Orders for {activeStudent.name}</div>
          {orders.map((o) => (
            <Link
              key={o.id}
              to={`/student/orders/${o.id}`}
              className="flex items-center justify-between rounded-xl border border-slate-200 bg-white p-3 hover:border-[#FC8019]"
            >
              <div className="text-xs">
                <div className="font-bold text-slate-900">{o.restaurantName}</div>
                <div className="text-[11px] text-slate-500">
                  {o.status} • {o.windowLabel || 'ASAP'}
                </div>
              </div>
              <ChevronRight className="h-4 w-4 text-slate-400" />
            </Link>
          ))}
        </div>
      )}
    </MobileShell>
  );
}
