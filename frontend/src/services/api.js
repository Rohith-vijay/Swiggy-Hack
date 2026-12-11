const API_BASE = '/api';

async function request(path, options = {}) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 15000);
  try {
    const res = await fetch(`${API_BASE}${path}`, {
      headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
      signal: controller.signal,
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
  } finally {
    clearTimeout(timer);
  }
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
  modifyOrderWindow: (id, payload) =>
    request(`/orders/${encodeURIComponent(id)}/window`, { method: 'PATCH', body: JSON.stringify(payload) }),
  getNotifications: (studentId = '') => request(`/notifications${studentId ? `?studentId=${encodeURIComponent(studentId)}` : ''}`),
  getBatches: () => request('/batches'),
  getBatch: (id) => request(`/batches/${encodeURIComponent(id)}`),
  optimizeBatches: (solverMode = 'auto', riderCapacity = null, maxDetourKm = null) => {
    const params = new URLSearchParams({ solverMode });
    if (riderCapacity) params.set('riderCapacity', String(riderCapacity));
    if (maxDetourKm) params.set('maxDetourKm', String(maxDetourKm));
    return request(`/batches/optimize?${params.toString()}`, { method: 'POST' });
  },
  updateBatchStatus: (id, status) =>
    request(`/batches/${encodeURIComponent(id)}/status`, { method: 'POST', body: JSON.stringify({ status }) }),
  getBusinessImpact: (assumptions = null) =>
    assumptions
      ? request('/analytics/business-impact', { method: 'POST', body: JSON.stringify(assumptions) })
      : request('/analytics/business-impact'),
  getBaselineComparison: (scenario = 'NORMAL') =>
    request(`/analytics/baseline-comparison?scenario=${encodeURIComponent(scenario)}`),
  getConfig: () => request('/config'),
  updateConfig: (settings) => request('/config', { method: 'POST', body: JSON.stringify(settings) }),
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
  mcpAddresses: () => request('/mcp/addresses'),
  mcpSearchRestaurants: (query, addressId = '') =>
    request(`/mcp/restaurants/search?query=${encodeURIComponent(query || '')}${addressId ? `&addressId=${encodeURIComponent(addressId)}` : ''}`),
  mcpRestaurantMenu: (restaurantId, addressId = '') =>
    request(`/mcp/restaurants/${encodeURIComponent(restaurantId)}/menu${addressId ? `?addressId=${encodeURIComponent(addressId)}` : ''}`),
  mcpCoupons: (restaurantId) => request(`/mcp/coupons?restaurantId=${encodeURIComponent(restaurantId || '')}`),

  // Swiggy Huddle Windows
  huddleState: () => request('/huddle/state'),
  huddleReset: () => request('/huddle/reset', { method: 'POST' }),
  huddleMessMenu: (senderName = 'Rohith') =>
    request('/huddle/mess/menu', { method: 'POST', body: JSON.stringify({ senderName }) }),
  huddleRateMess: (memberName, score, comment = '') =>
    request('/huddle/mess/rate', { method: 'POST', body: JSON.stringify({ memberName, score, comment }) }),
  huddleChatCommand: (payload) =>
    request('/huddle/chat/command', { method: 'POST', body: JSON.stringify(payload) }),
  huddleAddItem: (poolId, payload) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/add-item`, { method: 'POST', body: JSON.stringify(payload) }),
  huddleSimJoins: (poolId, count = 4) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/simulate-joins`, { method: 'POST', body: JSON.stringify({ count }) }),
  huddleCutoff: (poolId) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/cutoff`, { method: 'POST' }),
  huddleConfirmDryRun: (poolId) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/confirm-dry-run`, { method: 'POST' }),
  huddleUpdatePayment: (paymentId, status) =>
    request(`/huddle/payments/${encodeURIComponent(paymentId)}/status`, { method: 'POST', body: JSON.stringify({ status }) }),
  huddleRunner: (poolId, payload) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/runner`, { method: 'POST', body: JSON.stringify(payload) }),
  huddleDelegate: (poolId, payload) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/delegate`, { method: 'POST', body: JSON.stringify(payload) }),
  huddleSimulateWait: (poolId, minutes = 2) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/simulate-wait`, { method: 'POST', body: JSON.stringify({ minutes }) }),
  huddleVerifyPickup: (poolId, payload) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/verify-pickup`, { method: 'POST', body: JSON.stringify(payload) }),
  huddleEconomics: (members, restaurants, secondMembers) =>
    request(`/huddle/economics?members=${members}&restaurants=${restaurants}&secondMembers=${secondMembers}`),
  huddleSelectAddress: (addressId, label) =>
    request('/huddle/catalog/address', { method: 'POST', body: JSON.stringify({ addressId, label }) }),
  huddleMenu: (poolId, restaurantId) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/restaurants/${encodeURIComponent(restaurantId)}/menu`),
  huddleRemoveLine: (poolId, lineId) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/lines/${encodeURIComponent(lineId)}`, { method: 'DELETE' }),
  huddleQuote: (poolId, replaceExistingCart) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/quote`, { method: 'POST', body: JSON.stringify({ replaceExistingCart }) }),
  huddleDispatch: (poolId) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/dispatch`, { method: 'POST' }),
  huddleArrive: (poolId, delayMinutes) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/arrive`, { method: 'POST', body: JSON.stringify({ delayMinutes }) }),
  huddleTriggerMissed: () => request('/huddle/demo/trigger-missed', { method: 'POST' }),
  huddleTriggerHundred: () => request('/huddle/demo/trigger-hundred', { method: 'POST' }),
  huddleClock: (poolId, minutes) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/clock`, { method: 'POST', body: JSON.stringify({ minutes }) }),
  huddleNextEvent: (poolId) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/clock`, { method: 'POST', body: JSON.stringify({ nextEvent: true }) }),
  huddleFallbackChoice: (poolId, memberId, choice) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/fallback-choice`, { method: 'POST', body: JSON.stringify({ memberId, choice }) }),
  huddleUnavailable: (poolId, payload) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/unavailable`, { method: 'POST', body: JSON.stringify(payload) }),
  huddleResolveLine: (poolId, lineId, action, menuItemId) =>
    request(`/huddle/pools/${encodeURIComponent(poolId)}/lines/${encodeURIComponent(lineId)}/resolve`, {
      method: 'POST',
      body: JSON.stringify({ action, menuItemId }),
    }),
  huddlePayAll: (poolId) => request(`/huddle/pools/${encodeURIComponent(poolId)}/pay-all`, { method: 'POST' }),
  huddleTriggerFallback: () => request('/huddle/demo/trigger-fallback', { method: 'POST' }),

  // Older Student Web window rooms (no caps; the Student Web page now uses the pooled Huddle windows above)
  getStudentWindows: () => request('/student-windows'),
  getStudentWindow: (id) => request(`/student-windows/${encodeURIComponent(id)}`),
  createStudentWindow: (payload) => request('/student-windows', { method: 'POST', body: JSON.stringify(payload) }),
  joinStudentWindow: (id, payload) =>
    request(`/student-windows/${encodeURIComponent(id)}/join`, { method: 'POST', body: JSON.stringify(payload || {}) }),
  getStudentWindowChat: (id) => request(`/student-windows/${encodeURIComponent(id)}/chat`),
  sendStudentWindowChat: (id, payload) =>
    request(`/student-windows/${encodeURIComponent(id)}/chat`, { method: 'POST', body: JSON.stringify(payload) }),
};
