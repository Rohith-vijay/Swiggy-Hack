import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { api } from '../services/api';
import { useLivePolling } from '../hooks/useLivePolling';

const AppContext = createContext(null);

const createEmptyCart = () => ({
  restaurant: null,
  items: [],
  secondRestaurant: null,
  secondItems: [],
  deliveryMode: 'GATE_WINDOW',
  gateId: 'GATE-KL-MAIN',
  windowId: 'WIN-2030-2045',
  windowLabel: '8:30 PM–8:45 PM',
  paymentMethod: 'UPI',
  useLiveSwiggyMcp: false,
  swiggyAddressId: '',
  couponDiscount: 0,
  couponCode: '',
});

export function AppProvider({ children }) {
  const [mcpStatus, setMcpStatus] = useState({ connected: false, modeLabel: 'DEMO FALLBACK MODE' });
  const [simState, setSimState] = useState({
    running: false,
    simMinute: 0,
    simTimeStr: '8:00 PM',
    speed: 1,
    ticks: 0,
    lastEventMessage: 'Connecting to live simulation...',
    totalOrders: 0,
    totalBatches: 0,
  });
  const [students, setStudents] = useState([]);
  const [activeStudent, setActiveStudent] = useState({
    id: 'STU-ROHITH',
    name: 'Rohith',
    hostelBlock: 'Boys Hostel Block A',
    defaultGateId: 'GATE-KL-MAIN',
  });
  const [gates, setGates] = useState([]);
  const [restrictions, setRestrictions] = useState([]);
  const [cartsByStudent, setCartsByStudent] = useState(() => ({
    'STU-ROHITH': createEmptyCart(),
  }));
  const [activeGateWindowId, setActiveGateWindowId] = useState(null);
  const [notifications, setNotifications] = useState([]);
  const [refreshTick, setRefreshTick] = useState(0);

  const cart = cartsByStudent[activeStudent.id] || createEmptyCart();

  const setCart = useCallback(
    (updater) => {
      setCartsByStudent((prev) => {
        const current = prev[activeStudent.id] || createEmptyCart();
        const next = typeof updater === 'function' ? updater(current) : updater;
        return { ...prev, [activeStudent.id]: next };
      });
    },
    [activeStudent.id]
  );

  const triggerRefresh = useCallback(() => setRefreshTick((t) => t + 1), []);

  const loadGlobalData = useCallback(async () => {
    try {
      const [statusRes, simRes, studentsRes, gatesRes, notifRes] = await Promise.all([
        api.mcpStatus(),
        api.simState(),
        api.getStudents(),
        api.getGates(),
        api.getNotifications(),
      ]);
      setMcpStatus(statusRes);
      setSimState(simRes);
      setStudents(studentsRes || []);
      if (studentsRes?.length && !studentsRes.some((s) => s.id === activeStudent.id)) {
        setActiveStudent(studentsRes[0]);
      }
      setGates(gatesRes?.gates || []);
      setRestrictions(gatesRes?.restrictions || []);
      setNotifications(notifRes || []);
    } catch (err) {
      console.error('Failed loading global state', err);
    }
  }, [activeStudent.id]);

  const pollPulse = useCallback(async () => {
    try {
      const [simRes, notifRes] = await Promise.all([api.simState(), api.getNotifications()]);
      setSimState(simRes);
      setNotifications(notifRes || []);
    } catch {
      // Ignore transient poll glitches
    }
  }, []);

  useEffect(() => {
    loadGlobalData();
  }, [loadGlobalData, refreshTick]);

  useLivePolling(pollPulse, 1800, true);

  const addToCart = (restaurant, menuItem) => {
    setCart((prev) => {
      const toItem = () => ({
        menuItemId: menuItem.id,
        itemName: menuItem.name,
        unitPriceInr: menuItem.priceInr || menuItem.price || 199,
        isVeg: menuItem.veg ?? menuItem.isVeg ?? true,
        quantity: 1,
      });
      const mergeLine = (list) => {
        const ex = list.find((i) => i.menuItemId === menuItem.id);
        return ex
          ? list.map((i) => (i.menuItemId === menuItem.id ? { ...i, quantity: i.quantity + 1 } : i))
          : [...list, toItem()];
      };

      // Primary restaurant (empty or matches)
      if (!prev.restaurant || prev.restaurant.id === restaurant.id) {
        return { ...prev, restaurant, items: mergeLine(prev.items) };
      }
      // Second restaurant (DoubleDash in same shared window — no extra delivery fee!)
      if (!prev.secondRestaurant || prev.secondRestaurant.id === restaurant.id) {
        return { ...prev, secondRestaurant: restaurant, secondItems: mergeLine(prev.secondItems || []) };
      }
      // If a 3rd distinct restaurant is picked, replace 2nd slot
      return { ...prev, secondRestaurant: restaurant, secondItems: [toItem()] };
    });
  };

  const updateCartQty = (menuItemId, delta) => {
    setCart((prev) => {
      const nextPrimary = prev.items
        .map((i) => (i.menuItemId === menuItemId ? { ...i, quantity: i.quantity + delta } : i))
        .filter((i) => i.quantity > 0);
      const nextSecond = (prev.secondItems || [])
        .map((i) => (i.menuItemId === menuItemId ? { ...i, quantity: i.quantity + delta } : i))
        .filter((i) => i.quantity > 0);
      return {
        ...prev,
        items: nextPrimary,
        restaurant: nextPrimary.length === 0 ? null : prev.restaurant,
        secondItems: nextSecond,
        secondRestaurant: nextSecond.length === 0 ? null : prev.secondRestaurant,
      };
    });
  };

  const clearCart = () => {
    setCart((prev) => ({
      ...prev,
      restaurant: null,
      items: [],
      secondRestaurant: null,
      secondItems: [],
      couponDiscount: 0,
      couponCode: '',
    }));
  };

  return (
    <AppContext.Provider
      value={{
        mcpStatus,
        simState,
        setSimState,
        students,
        activeStudent,
        setActiveStudent,
        gates,
        restrictions,
        cart,
        setCart,
        addToCart,
        updateCartQty,
        clearCart,
        activeGateWindowId,
        setActiveGateWindowId,
        notifications,
        refreshTick,
        triggerRefresh,
        loadGlobalData,
      }}
    >
      {children}
    </AppContext.Provider>
  );
}

export function useApp() {
  return useContext(AppContext);
}
