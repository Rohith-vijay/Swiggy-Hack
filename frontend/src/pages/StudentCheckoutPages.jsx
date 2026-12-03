import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  CheckCircle2,
  Clock,
  MapPin,
  ShieldCheck,
  Sparkles,
  Truck,
  Zap,
  AlertTriangle,
  Bell,
  ChevronRight,
  Plus,
  Minus,
} from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';
import { useLivePolling } from '../hooks/useLivePolling';
import MobileShell from '../layouts/StudentMobileLayout';

export function CartCheckoutPage() {
  const { cart, setCart, updateCartQty, gates } = useApp();
  const [coupons, setCoupons] = useState([]);
  const navigate = useNavigate();

  useEffect(() => {
    if (cart.restaurant?.id) {
      api.mcpCoupons(cart.restaurant.id).then((r) => setCoupons(r.coupons || [])).catch(() => {});
    }
  }, [cart.restaurant?.id]);

  const itemTotal = cart.items.reduce((s, i) => s + i.unitPriceInr * i.quantity, 0);
  const taxes = Math.round(itemTotal * 0.05 * 100) / 100;
  const isGateWindow = cart.deliveryMode === 'GATE_WINDOW';
  const baseFee = 45;
  const potentialSavings = isGateWindow ? 4 : 0;
  const selectedGate = gates.find((g) => g.id === cart.gateId);

  return (
    <MobileShell title="Cart & Checkout" subtitle={cart.restaurant?.name || 'Empty Cart'} backTo="/student/restaurants">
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
            {cart.items.map((item) => (
              <div key={item.menuItemId} className="flex items-center justify-between gap-2 text-xs">
                <div className="flex-1">
                  <div className="font-bold text-slate-900">{item.itemName}</div>
                  <div className="text-slate-500">₹{item.unitPriceInr} each</div>
                </div>
                <div className="flex items-center gap-2 rounded-lg border border-slate-200 px-2 py-1">
                  <button onClick={() => updateCartQty(item.menuItemId, -1)} className="cursor-pointer"><Minus className="h-3 w-3" /></button>
                  <span className="font-bold">{item.quantity}</span>
                  <button onClick={() => updateCartQty(item.menuItemId, 1)} className="cursor-pointer"><Plus className="h-3 w-3" /></button>
                </div>
                <div className="w-14 text-right font-bold">₹{item.unitPriceInr * item.quantity}</div>
              </div>
            ))}
          </div>

          {/* Delivery Mode Summary Card */}
          <div className="rounded-2xl border border-slate-200 bg-white p-3.5 space-y-2.5">
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold text-slate-900">Delivery Experience</span>
              <Link to="/student/delivery-mode" className="text-xs font-bold text-[#FC8019]">Change</Link>
            </div>
            <div className={`rounded-xl p-2.5 text-xs ${isGateWindow ? 'bg-emerald-50 border border-emerald-200 text-emerald-900' : 'bg-slate-100 text-slate-800'}`}>
              <div className="font-bold">{isGateWindow ? 'Gate Windows (Coordinated)' : 'Standard ASAP Delivery'}</div>
              {isGateWindow && (
                <div className="text-[11px] mt-0.5">
                  {selectedGate?.name || cart.gateId} • {cart.windowLabel}
                </div>
              )}
            </div>
            {isGateWindow && (
              <div className="grid grid-cols-2 gap-2 text-[11px]">
                <Link to="/student/gate" className="rounded-lg border border-slate-200 p-2 font-semibold hover:border-[#FC8019]">
                  📍 Change Gate
                </Link>
                <Link to="/student/window" className="rounded-lg border border-slate-200 p-2 font-semibold hover:border-[#FC8019]">
                  🕒 Change Window
                </Link>
              </div>
            )}
          </div>

          {/* Bill Breakdown */}
          <div className="rounded-2xl border border-slate-200 bg-white p-3.5 space-y-2 text-xs">
            <div className="font-bold text-slate-900">Bill Details</div>
            <div className="flex justify-between text-slate-600">
              <span>Item Total</span>
              <span>₹{itemTotal.toFixed(2)}</span>
            </div>
            <div className="flex justify-between text-slate-600">
              <span>Standard Delivery Fee</span>
              <span>₹{baseFee.toFixed(2)}</span>
            </div>
            {isGateWindow && (
              <div className="flex justify-between text-emerald-700 font-semibold">
                <span>Potential Gate Windows Discount (if batched)</span>
                <span>-₹{potentialSavings.toFixed(2)}</span>
              </div>
            )}
            <div className="flex justify-between text-slate-600">
              <span>Taxes & GST (5%)</span>
              <span>₹{taxes.toFixed(2)}</span>
            </div>
            <div className="border-t border-slate-200 pt-2 flex justify-between font-extrabold text-sm text-slate-900">
              <span>Estimated Payable</span>
              <span>₹{(itemTotal + taxes + baseFee - potentialSavings).toFixed(2)}</span>
            </div>
          </div>

          {coupons.length > 0 && (
            <div className="rounded-xl border border-slate-200 bg-white p-3 text-[11px] text-slate-600">
              <strong className="text-slate-800">Offers Info:</strong> {coupons[0].description}
            </div>
          )}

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
    <MobileShell title="Choose Delivery Mode" subtitle="ASAP vs Gate Windows" backTo="/student/cart">
      <div className="space-y-3">
        <button
          onClick={() => selectMode('GATE_WINDOW')}
          className={`w-full text-left rounded-2xl border-2 p-4 space-y-2 transition cursor-pointer ${
            cart.deliveryMode === 'GATE_WINDOW' ? 'border-emerald-500 bg-emerald-50/50' : 'border-slate-200 bg-white'
          }`}
        >
          <div className="flex items-center justify-between">
            <span className="inline-flex items-center gap-1.5 font-display text-sm font-extrabold text-slate-900">
              <Sparkles className="h-4 w-4 text-emerald-600" />
              Gate Windows (Recommended)
            </span>
            <span className="rounded-full bg-emerald-600 px-2.5 py-0.5 text-[10px] font-bold text-white">
              Save ₹4 if batched
            </span>
          </div>
          <p className="text-xs text-slate-600">
            Select your campus gate and a 15-min arrival window. Your independent order is paired with compatible nearby orders so you never wait at the gate.
          </p>
          <div className="text-[11px] font-semibold text-emerald-800">
            Proposed Fee: ₹41 (when coordinated) / ₹45 (if solo route)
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
            Immediate solo dispatch as soon as the restaurant finishes preparing. Exact arrival minute depends on traffic.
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
    <MobileShell title="Select Campus Gate" subtitle="KL University Designated Collection Bays" backTo="/student/delivery-mode">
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
    </MobileShell>
  );
}

export function WindowSelectionPage() {
  const { cart, setCart } = useApp();
  const [windows, setWindows] = useState([]);
  const navigate = useNavigate();

  useEffect(() => {
    api.getWindows(cart.gateId, cart.restaurant?.id || '').then(setWindows).catch(() => {});
  }, [cart.gateId, cart.restaurant?.id]);

  return (
    <MobileShell title="Select Time Window" subtitle="15-Minute Coordinated Gate Slots" backTo="/student/gate">
      <div className="space-y-2.5">
        {windows.map((w) => {
          const selected = cart.windowId === w.id;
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
              <div className="flex items-center justify-between">
                <span className="font-display text-sm font-bold text-slate-900 flex items-center gap-1.5">
                  <Clock className="h-4 w-4 text-[#FC8019]" /> {w.label}
                </span>
                {w.compatibleActiveOrders > 0 ? (
                  <span className="rounded-full bg-emerald-600 px-2 py-0.5 text-[10px] font-bold text-white">
                    {w.compatibleActiveOrders} order{w.compatibleActiveOrders > 1 ? 's' : ''} in slot • -₹4 likely
                  </span>
                ) : (
                  <span className="rounded-full bg-slate-200 px-2 py-0.5 text-[10px] font-semibold text-slate-700">
                    Open slot
                  </span>
                )}
              </div>
              <div className="flex items-center justify-between text-[11px] text-slate-500">
                <span>Capacity: {w.bookedOrders}/{w.maxOrders} orders</span>
                <span>{w.feasibleForSelection ? `Est. ready+travel ~${w.estimatedReadyArrivalMinutes}m` : 'Too soon for prep+travel'}</span>
              </div>
            </button>
          );
        })}
      </div>
    </MobileShell>
  );
}

export function OrderConfirmPage() {
  const { activeStudent, cart, clearCart, gates, mcpStatus, triggerRefresh } = useApp();
  const [confirmedCheck, setConfirmedCheck] = useState(false);
  const [useLiveMcp, setUseLiveMcp] = useState(false);
  const [paymentMethod, setPaymentMethod] = useState('Cash');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const navigate = useNavigate();

  const itemTotal = cart.items.reduce((s, i) => s + i.unitPriceInr * i.quantity, 0);
  const taxes = Math.round(itemTotal * 0.05 * 100) / 100;
  const fee = cart.deliveryMode === 'GATE_WINDOW' ? 41 : 45;
  const total = itemTotal + taxes + fee;
  const gateName = gates.find((g) => g.id === cart.gateId)?.name || cart.gateId;

  const handlePlace = async () => {
    setError('');
    setSubmitting(true);
    try {
      const order = await api.placeOrder({
        clientRequestId: `UI-${activeStudent.id}-${Date.now()}`,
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
                <span>{i.quantity} × {i.itemName}</span>
                <span>₹{i.quantity * i.unitPriceInr}</span>
              </div>
            ))}
            <div className="border-t border-slate-200 pt-2 space-y-1">
              <div className="flex justify-between"><span>Delivery Mode</span><strong>{cart.deliveryMode}</strong></div>
              <div className="flex justify-between"><span>Gate</span><strong>{gateName}</strong></div>
              {cart.deliveryMode === 'GATE_WINDOW' && (
                <div className="flex justify-between"><span>Window</span><strong>{cart.windowLabel}</strong></div>
              )}
              <div className="flex justify-between text-sm font-extrabold text-slate-900 pt-1">
                <span>Total Payable</span><span>₹{total.toFixed(2)}</span>
              </div>
            </div>
          </div>

          <div className="rounded-2xl border border-slate-200 bg-white p-3.5 space-y-2 text-xs">
            <div className="font-bold text-slate-900">Payment & Execution Mode</div>
            <select
              value={paymentMethod}
              onChange={(e) => setPaymentMethod(e.target.value)}
              className="w-full rounded-lg border border-slate-200 p-2 text-xs font-semibold"
            >
              <option value="Cash">Cash on Delivery (COD)</option>
              <option value="UPI">UPI (Simulated in Demo)</option>
            </select>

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
  const { activeStudent, notifications } = useApp();
  const [orders, setOrders] = useState([]);
  const [selectedOrder, setSelectedOrder] = useState(null);
  const [timeline, setTimeline] = useState([]);

  const refreshTracking = React.useCallback(() => {
    api.getOrders(activeStudent.id).then(setOrders).catch(() => {});
    if (id) {
      api.getOrder(id).then((res) => {
        setSelectedOrder(res.order);
        setTimeline(res.timeline || []);
      }).catch(() => {});
    }
  }, [id, activeStudent.id]);

  useLivePolling(refreshTracking, 2000, true);

  const studentNotifs = notifications.filter((n) => n.studentId === activeStudent.id);

  return (
    <MobileShell title="Order Tracking & Alerts" subtitle={`${activeStudent.name}'s Live Status`} backTo="/student">
      {selectedOrder && (
        <div className="rounded-2xl border border-slate-200 bg-white p-4 space-y-3">
          <div className="flex items-center justify-between">
            <div>
              <div className="text-xs font-extrabold text-slate-900">{selectedOrder.restaurantName}</div>
              <div className="text-[11px] text-slate-500">{selectedOrder.id} • {selectedOrder.dataSource}</div>
            </div>
            <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-[10px] font-bold text-emerald-800">
              {selectedOrder.status}
            </span>
          </div>

          <div className="rounded-xl bg-slate-50 p-3 text-xs space-y-1">
            <div><strong>Gate:</strong> {selectedOrder.gateName}</div>
            <div><strong>Window:</strong> {selectedOrder.windowLabel || 'ASAP'}</div>
            {selectedOrder.batchId && (
              <div>
                <strong>Assigned Batch:</strong>{' '}
                <Link to={`/ops/batches/${selectedOrder.batchId}`} className="text-[#FC8019] font-bold underline">
                  {selectedOrder.batchId}
                </Link>
              </div>
            )}
            {selectedOrder.studentDiscountInr > 0 && (
              <div className="text-emerald-700 font-bold">
                Coordinated Savings Applied: -₹{selectedOrder.studentDiscountInr} fee discount
              </div>
            )}
            {selectedOrder.splitReason && (
              <div className="text-blue-700 text-[11px] mt-1 bg-blue-50 p-2 rounded-lg">
                <strong>Routing Note:</strong> {selectedOrder.splitReason}
              </div>
            )}
          </div>

          <div className="space-y-2 pt-1">
            <div className="text-[11px] font-bold uppercase text-slate-500">Status Timeline</div>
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
      )}

      {studentNotifs.length > 0 && (
        <div className="space-y-2">
          <div className="text-[11px] font-bold uppercase text-slate-500 flex items-center gap-1">
            <Bell className="h-3.5 w-3.5 text-[#FC8019]" /> Gate Notifications (Simulated)
          </div>
          {studentNotifs.map((n) => (
            <div key={n.id} className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs">
              <div className="font-bold text-emerald-900">{n.title}</div>
              <div className="text-[11px] text-emerald-800 mt-0.5">{n.message}</div>
            </div>
          ))}
        </div>
      )}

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
              <div className="text-[11px] text-slate-500">{o.status} • {o.windowLabel || 'ASAP'}</div>
            </div>
            <ChevronRight className="h-4 w-4 text-slate-400" />
          </Link>
        ))}
      </div>
    </MobileShell>
  );
}
