import React, { Suspense, lazy } from 'react';
import { BrowserRouter, Routes, Route } from 'react-router-dom';
import { AppProvider } from './context/AppContext';
import AppShell from './layouts/AppShell';
import LandingPage from './pages/LandingPage';
import StudentPooledPage from './pages/StudentPooledPage';
import StudentMobileLayout from './layouts/StudentMobileLayout';
import {
  StudentHomePage,
  RestaurantDiscoveryPage,
  RestaurantMenuPage,
} from './pages/StudentDiscoveryPages';
import {
  CartCheckoutPage,
  DeliveryModePage,
  GateSelectionPage,
  WindowSelectionPage,
  OrderConfirmPage,
  OrderTrackingPage,
} from './pages/StudentCheckoutPages';

const OpsDashboardPage = lazy(() => import('./pages/OpsDashboardPage'));
const BatchDetailPage = lazy(() => import('./pages/BatchDetailPage'));
const BusinessImpactPage = lazy(() => import('./pages/BusinessImpactPage'));
const McpConsolePage = lazy(() => import('./pages/McpConsolePage'));
const HuddleChatPage = lazy(() => import('./pages/HuddleChatPage'));

function RouteLoader() {
  return (
    <div className="mx-auto max-w-6xl px-4 py-12 text-center text-sm text-slate-500">
      Loading Swiggy Huddle Windows view...
    </div>
  );
}

function StudentGateWindowsPage() {
  return (
    <StudentMobileLayout
      title="Gate Windows"
      subtitle="Pooled windows: same as the group chat"
      backTo="/student"
      hideCartBar
    >
      <StudentPooledPage />
    </StudentMobileLayout>
  );
}

export default function App() {
  return (
    <AppProvider>
      <BrowserRouter>
        <AppShell>
          <Suspense fallback={<RouteLoader />}>
            <Routes>
              <Route path="/" element={<LandingPage />} />
              <Route path="/chat" element={<HuddleChatPage />} />
              <Route path="/student" element={<StudentHomePage />} />
              <Route path="/student/gate-windows" element={<StudentGateWindowsPage />} />
              <Route path="/student/restaurants" element={<RestaurantDiscoveryPage />} />
              <Route path="/student/restaurants/:id" element={<RestaurantMenuPage />} />
              <Route path="/student/cart" element={<CartCheckoutPage />} />
              <Route path="/student/delivery-mode" element={<DeliveryModePage />} />
              <Route path="/student/gate" element={<GateSelectionPage />} />
              <Route path="/student/window" element={<WindowSelectionPage />} />
              <Route path="/student/confirm" element={<OrderConfirmPage />} />
              <Route path="/student/orders" element={<OrderTrackingPage />} />
              <Route path="/student/orders/:id" element={<OrderTrackingPage />} />
              <Route path="/ops" element={<OpsDashboardPage />} />
              <Route path="/ops/batches/:id" element={<BatchDetailPage />} />
              <Route path="/business" element={<BusinessImpactPage />} />
              <Route path="/mcp" element={<McpConsolePage />} />
            </Routes>
          </Suspense>
        </AppShell>
      </BrowserRouter>
    </AppProvider>
  );
}
