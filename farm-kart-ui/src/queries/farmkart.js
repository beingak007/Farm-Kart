import { keepPreviousData, useMutation, useQueries, useQuery, useQueryClient } from '@tanstack/react-query';
import * as api from '../api/farmkart';
import { useAuth } from '../context/AuthContext';

export const keys = {
  products: (filters) => ['products', 'list', filters],
  product: (id) => ['products', 'detail', String(id)],
  categories: ['categories'],
  order: (id) => ['orders', String(id)],
  seller: (id) => ['sellers', String(id)],
};

const useToken = () => useAuth().auth?.accessToken;

export function useProducts(filters) {
  const token = useToken();
  return useQuery({
    queryKey: keys.products(filters),
    queryFn: ({ signal }) => api.listProducts(filters, token, signal),
    placeholderData: keepPreviousData,
  });
}

const productQuery = (id, token) => ({
  queryKey: keys.product(id),
  queryFn: ({ signal }) => api.getProduct(id, token, signal),
});

export function useProduct(id) {
  return useQuery(productQuery(id, useToken()));
}

export function useProductsById(ids) {
  const token = useToken();
  return useQueries({ queries: ids.map((id) => productQuery(id, token)) });
}

export function useCategories() {
  const token = useToken();
  return useQuery({
    queryKey: keys.categories,
    queryFn: ({ signal }) => api.listCategories(token, signal),
    staleTime: 5 * 60_000,
  });
}

const orderQuery = (id, token) => ({
  queryKey: keys.order(id),
  queryFn: ({ signal }) => api.getOrder(id, token, signal),
});

export function useOrder(id) {
  return useQuery(orderQuery(id, useToken()));
}

export function useOrdersById(ids) {
  const token = useToken();
  return useQueries({ queries: ids.map((id) => orderQuery(id, token)) });
}

export function useSeller(id) {
  const token = useToken();
  return useQuery({
    queryKey: keys.seller(id),
    queryFn: ({ signal }) => api.getSeller(id, token, signal),
    enabled: Boolean(id),
  });
}

export function useCreateOrder() {
  const token = useToken();
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body) => api.createOrder(body, token),
    onSuccess: (order) => client.setQueryData(keys.order(order.id), order),
  });
}

export function useCancelOrder() {
  const token = useToken();
  const client = useQueryClient();
  return useMutation({
    mutationFn: (id) => api.cancelOrder(id, token),
    onSuccess: (order) => client.setQueryData(keys.order(order.id), order),
  });
}

export function useOnboardSeller() {
  const token = useToken();
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body) => api.onboardSeller(body, token),
    onSuccess: (seller) => client.setQueryData(keys.seller(seller.id), seller),
  });
}

export function useCreateProduct() {
  const token = useToken();
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body) => api.createProduct(body, token),
    onSuccess: () => client.invalidateQueries({ queryKey: ['products', 'list'] }),
  });
}

// ── Warehouses & mandi prices ───────────────────────────────────────────────

export function useNearbyWarehouses(params) {
  const token = useToken();
  return useQuery({
    queryKey: ['warehouses', 'nearby', params],
    queryFn: ({ signal }) => api.findNearbyWarehouses(params, token, signal),
    enabled: Boolean(params),
  });
}

export function useAvailableWarehouses(params) {
  const token = useToken();
  return useQuery({
    queryKey: ['warehouses', 'available', params],
    queryFn: ({ signal }) => api.findAvailableWarehouses(params, token, signal),
    enabled: Boolean(params),
  });
}

export function useWarehouseDetail(id) {
  const token = useToken();
  return useQuery({
    queryKey: ['warehouses', 'detail', String(id)],
    queryFn: ({ signal }) => api.getWarehouseDetail(id, token, signal),
    enabled: Boolean(id),
  });
}

export function useBookWarehouse() {
  const token = useToken();
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body) => api.bookWarehouse(body, token),
    // capacities change after a booking
    onSuccess: () => client.invalidateQueries({ queryKey: ['warehouses'] }),
  });
}

export function useSmartBookWarehouse() {
  const token = useToken();
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body) => api.smartBookWarehouse(body, token),
    onSuccess: () => client.invalidateQueries({ queryKey: ['warehouses'] }),
  });
}

// Reference data changes once a day at most — cache it hard.
const REF_STALE = 30 * 60_000;

export function useMandiStates() {
  const token = useToken();
  return useQuery({
    queryKey: ['mandi', 'states'],
    queryFn: ({ signal }) => api.mandiStates(token, signal),
    staleTime: REF_STALE,
  });
}

export function useMandiDistricts(stateId) {
  const token = useToken();
  return useQuery({
    queryKey: ['mandi', 'districts', String(stateId)],
    queryFn: ({ signal }) => api.mandiDistricts(stateId, token, signal),
    enabled: Boolean(stateId),
    staleTime: REF_STALE,
  });
}

export function useMandiCommodities() {
  const token = useToken();
  return useQuery({
    queryKey: ['mandi', 'commodities'],
    queryFn: ({ signal }) => api.mandiCommodities(token, signal),
    staleTime: REF_STALE,
  });
}

export function useMandiPriceSearch(params) {
  const token = useToken();
  return useQuery({
    queryKey: ['mandi', 'prices', params],
    queryFn: ({ signal }) => api.searchMandiPrices(params, token, signal),
    enabled: Boolean(params),
    placeholderData: keepPreviousData,
    staleTime: 10 * 60_000,
  });
}

export function useMandiDistrictWise(params) {
  const token = useToken();
  return useQuery({
    queryKey: ['mandi', 'district-wise', params],
    queryFn: ({ signal }) => api.mandiDistrictWise(params, token, signal),
    enabled: Boolean(params),
    staleTime: 10 * 60_000,
  });
}

export function useMandiPriceHistory(params) {
  const token = useToken();
  return useQuery({
    queryKey: ['mandi', 'history', params],
    queryFn: ({ signal }) => api.mandiPriceHistory(params, token, signal),
    enabled: Boolean(params),
    staleTime: 10 * 60_000,
  });
}

export function useMandiLastSync() {
  const token = useToken();
  return useQuery({
    queryKey: ['mandi', 'last-sync'],
    queryFn: ({ signal }) => api.mandiLastSync(token, signal),
    staleTime: 10 * 60_000,
  });
}

/** Yard buying-price board — public read, visible on the explore pages without login. */
export function useYardPriceBoard(filters = {}) {
  const token = useToken();
  return useQuery({
    queryKey: ['yard-prices', filters],
    queryFn: ({ signal }) => api.yardPriceBoard(filters, token, signal),
    staleTime: 5 * 60_000,
  });
}
