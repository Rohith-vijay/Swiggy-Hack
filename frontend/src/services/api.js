const API_BASE = '/api';

async function request(path, options = {}) {
  const res = await fetch(`${API_BASE}${path}`, {
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options,
  });
  const text = await res.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  if (!res.ok) {
    const msg = (data && (data.message || data.error)) || `Request failed (${res.status})`;
    throw new Error(msg);
  }
  return data;
}

export const api = {
  getCampuses: () => request('/campuses'),
  getGates: (campusId = 'CAMPUS-KLU') => request(`/gates?campusId=${encodeURIComponent(campusId)}`),
  getWindows: (gateId = 'GATE-KL-MAIN', restaurantId = '') =>
    request(`/windows?gateId=${encodeURIComponent(gateId)}${restaurantId ? `&restaurantId=${encodeURIComponent(restaurantId)}` : ''}`),
  getStudents: () => request('/students'),
  getRestaurants: () => request('/restaurants'),
  getRiders: () => request('/riders'),
  getOrders: (studentId = '') => request(`/orders${studentId ? `?studentId=${encodeURIComponent(studentId)}` : ''}`),
  getOrder: (id) => request(`/orders/${encodeURIComponent(id)}`),
  placeOrder: (payload) => request('/orders', { method: 'POST', body: JSON.stringify(payload) }),
  getNotifications: (studentId = '') => request(`/notifications${studentId ? `?studentId=${encodeURIComponent(studentId)}` : ''}`),
  getBatches: () => request('/batches'),
  getBatch: (id) => request(`/batches/${encodeURIComponent(id)}`),
  optimizeBatches: (solverMode = 'auto', riderCapacity = null, maxDetourKm = null) => {
    const params = new URLSearchParams({ solverMode });
    if (riderCapacity) params.set('riderCapacity', String(riderCapacity));
    if (maxDetourKm) params.set('maxDetourKm', String(maxDetourKm));
    return request(`/batches/optimize?${params.toString()}`, { method: 'POST' });
  },
  updateBatchStatus: (id, status) => request(`/batches/${encodeURIComponent(id)}/status`, { method: 'POST', body: JSON.stringify({ status }) }),
  getBusinessImpact: (assumptions = null) =>
    assumptions
      ? request('/analytics/business-impact', { method: 'POST', body: JSON.stringify(assumptions) })
      : request('/analytics/business-impact'),
  demoReset: () => request('/demo/reset', { method: 'POST' }),
  demoRunKl: () => request('/demo/run-kl-scenario', { method: 'POST' }),
  demoSimulateArrival: () => request('/demo/simulate-arrival', { method: 'POST' }),
  demoStressTest: (scenario) => request(`/demo/stress-test/${encodeURIComponent(scenario)}`, { method: 'POST' }),

  // Continuous Live Campus Simulation
  simState: () => request('/simulation/state'),
  simStart: () => request('/simulation/start', { method: 'POST' }),
  simPause: () => request('/simulation/pause', { method: 'POST' }),
  simSpeed: (speed) => request(`/simulation/speed/${speed}`, { method: 'POST' }),
  simTick: (minutes = 1) => request(`/simulation/tick?minutes=${minutes}`, { method: 'POST' }),
  simSpawnWave: () => request('/simulation/spawn-wave', { method: 'POST' }),
  simKitchenDelay: () => request('/simulation/kitchen-delay', { method: 'POST' }),
  simReset: () => request('/simulation/reset', { method: 'POST' }),

  // Swiggy MCP Layer
  mcpStatus: () => request('/mcp/status'),
  mcpCapabilities: () => request('/mcp/capabilities'),
  mcpStartOAuth: (redirectUri) => request('/mcp/oauth/start', { method: 'POST', body: JSON.stringify({ redirectUri }) }),
  mcpSetToken: (token) => request('/mcp/oauth/token', { method: 'POST', body: JSON.stringify({ token }) }),
  mcpDisconnect: () => request('/mcp/oauth/disconnect', { method: 'POST' }),
  mcpToolsList: () => request('/mcp/tools/list'),
  mcpSearchRestaurants: (query, addressId = '') =>
    request(`/mcp/restaurants/search?query=${encodeURIComponent(query || '')}${addressId ? `&addressId=${encodeURIComponent(addressId)}` : ''}`),
  mcpRestaurantMenu: (restaurantId, addressId = '') =>
    request(`/mcp/restaurants/${encodeURIComponent(restaurantId)}/menu${addressId ? `?addressId=${encodeURIComponent(addressId)}` : ''}`),
  mcpCoupons: (restaurantId) => request(`/mcp/coupons?restaurantId=${encodeURIComponent(restaurantId || '')}`),
};
