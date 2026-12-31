import { ApiClientError, parseApiResponse } from './errors';

const API_BASE = '/farm-kart/api/v1';
export const UNAUTHORIZED_EVENT = 'farmkart:unauthorized';

/** Fetch without the global loading bar: TanStack Query tracks pending state per screen. */
async function call(path, token, { method = 'GET', body, signal } = {}) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  if (body) headers['Content-Type'] = 'application/json';

  const response = await fetch(`${API_BASE}${path}`, {
    method,
    headers,
    signal,
    body: body ? JSON.stringify(body) : undefined,
  });
  if (response.status === 401) {
    window.dispatchEvent(new Event(UNAUTHORIZED_EVENT));
    throw new ApiClientError({ error: { message: 'Your session expired. Please sign in again.' } }, 401);
  }
  return (await parseApiResponse(response)).data;
}

export function listProducts(filters, token, signal) {
  const params = new URLSearchParams();
  Object.entries(filters).forEach(([key, value]) => {
    if (value !== '' && value !== null && value !== undefined) params.set(key, value);
  });
  return call(`/products?${params}`, token, { signal });
}

export const getProduct = (id, token, signal) => call(`/products/${id}`, token, { signal });
export const createProduct = (body, token) => call('/products', token, { method: 'POST', body });
export const listCategories = (token, signal) => call('/catalog/categories', token, { signal });
export const createOrder = (body, token) => call('/orders', token, { method: 'POST', body });
export const getOrder = (id, token, signal) => call(`/orders/${id}`, token, { signal });
export const cancelOrder = (id, token) => call(`/orders/${id}/cancel`, token, { method: 'PUT' });
export const onboardVendor = (body, token) => call('/vendors', token, { method: 'POST', body });
export const getVendor = (id, token, signal) => call(`/vendors/${id}`, token, { signal });

// ── Warehouses (farmer storage rental) ──────────────────────────────────────
const qs = (filters) => {
  const params = new URLSearchParams();
  Object.entries(filters).forEach(([key, value]) => {
    if (value !== '' && value !== null && value !== undefined) params.set(key, value);
  });
  return params;
};

export const findNearbyWarehouses = (filters, token, signal) =>
  call(`/warehouses/nearby?${qs(filters)}`, token, { signal });
export const findAvailableWarehouses = (filters, token, signal) =>
  call(`/warehouses/available?${qs(filters)}`, token, { signal });
export const getWarehouseDetail = (id, token, signal) =>
  call(`/warehouses/${id}/detail`, token, { signal });
export const bookWarehouse = (body, token) =>
  call('/warehouses/book', token, { method: 'POST', body });
export const smartBookWarehouse = (body, token) =>
  call('/warehouses/smart-book', token, { method: 'POST', body });

// ── Mandi prices (FARM-031: government open data, public reads) ─────────────
export const mandiStates = (token, signal) => call('/states', token, { signal });
export const mandiDistricts = (stateId, token, signal) =>
  call(`/districts?stateId=${stateId}`, token, { signal });
export const mandiMarkets = (districtId, token, signal) =>
  call(`/markets?districtId=${districtId}`, token, { signal });
export const mandiCommodities = (token, signal) => call('/commodities', token, { signal });
export const searchMandiPrices = (filters, token, signal) =>
  call(`/mandi-prices?${qs(filters)}`, token, { signal });
export const mandiDistrictWise = (filters, token, signal) =>
  call(`/mandi-prices/district-wise?${qs(filters)}`, token, { signal });
export const mandiPriceHistory = (filters, token, signal) =>
  call(`/mandi-prices/history?${qs(filters)}`, token, { signal });
export const mandiLastSync = (token, signal) =>
  call('/mandi-prices/last-sync', token, { signal });
export const yardPriceBoard = (filters, token, signal) =>
  call(`/market-prices/yard?${qs(filters)}`, token, { signal });
export const publishYardPrice = (body, token) =>
  call('/market-prices/yard', token, { method: 'POST', body });

// ── Framework view metadata (metadata-driven rendering) ─────────────────────
export const getViewMetadata = (model, view, token, signal) =>
  call(`/framework/models/${model}/views/${view}/grid`, token, { signal });

// ── Yard requests (farmer offers produce; yard accepts before delivery) ─────
export const listMyYardRequests = (page, token, signal) =>
  call(`/yard-requests/mine?${qs({ page, size: 10 })}`, token, { signal });
export const listYardInbox = (filters, token, signal) =>
  call(`/yard-requests/all?${qs(filters)}`, token, { signal });
export const createYardRequest = (body, token) =>
  call('/yard-requests', token, { method: 'POST', body });
export const cancelYardRequest = (id, token) =>
  call(`/yard-requests/${id}/cancel`, token, { method: 'PATCH' });
export const completeYardRequest = (id, token) =>
  call(`/yard-requests/${id}/complete`, token, { method: 'PATCH' });
export const acceptYardRequest = (id, note, token) =>
  call(`/yard-requests/${id}/accept`, token, { method: 'PATCH', body: { note } });
export const rejectYardRequest = (id, note, token) =>
  call(`/yard-requests/${id}/reject`, token, { method: 'PATCH', body: { note } });
