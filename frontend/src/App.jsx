import React from 'react';
import { BrowserRouter, Routes, Route } from 'react-router-dom';
import { AppProvider } from './context/AppContext';
import AppShell from './layouts/AppShell';
import LandingPage from './pages/LandingPage';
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
import OpsDashboardPage from './pages/OpsDashboardPage';
import BatchDetailPage from './pages/BatchDetailPage';
import BusinessImpactPage from './pages/BusinessImpactPage';
import McpConsolePage from './pages/McpConsolePage';

export default function App() {
  return (
    <AppProvider>
      <BrowserRouter>
        <AppShell>
          <Routes>
              <Route path="/" element={<LandingPage />} />
              <Route path="/student" element={<StudentHomePage />} />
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
        </AppShell>
      </BrowserRouter>
    </AppProvider>
  );
}
