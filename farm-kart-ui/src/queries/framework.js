import { useMutation, useQuery, useQueryClient, keepPreviousData } from '@tanstack/react-query';
import * as api from '../api/farmkart';
import { useAuth } from '../context/AuthContext';

const useToken = () => useAuth().auth?.accessToken;

/**
 * View metadata from the framework (fk_views / fk_view_fields): tells the UI
 * WHAT to render — grid or cards, which fields, in which card slot. Cached
 * long: admins change it rarely, and the screen falls back gracefully.
 */
export function useViewMetadata(model, view) {
  const token = useToken();
  return useQuery({
    queryKey: ['framework', 'view', model, view],
    queryFn: ({ signal }) => api.getViewMetadata(model, view, token, signal),
    staleTime: 5 * 60 * 1000,
    retry: 1,
  });
}

export function useMyYardRequests(page) {
  const token = useToken();
  return useQuery({
    queryKey: ['yard-requests', 'mine', page],
    queryFn: ({ signal }) => api.listMyYardRequests(page, token, signal),
    placeholderData: keepPreviousData,
    enabled: Boolean(token),
  });
}

export function useYardInbox(filters) {
  const token = useToken();
  return useQuery({
    queryKey: ['yard-requests', 'inbox', filters],
    queryFn: ({ signal }) => api.listYardInbox(filters, token, signal),
    placeholderData: keepPreviousData,
    enabled: Boolean(token),
  });
}

/** One mutation hook per action; each refreshes every yard-request list. */
function useYardRequestAction(action) {
  const token = useToken();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (vars) => action(vars, token),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['yard-requests'] }),
  });
}

export const useCreateYardRequest = () =>
  useYardRequestAction((body, token) => api.createYardRequest(body, token));
export const useCancelYardRequest = () =>
  useYardRequestAction((id, token) => api.cancelYardRequest(id, token));
export const useCompleteYardRequest = () =>
  useYardRequestAction((id, token) => api.completeYardRequest(id, token));
export const useAcceptYardRequest = () =>
  useYardRequestAction(({ id, note }, token) => api.acceptYardRequest(id, note, token));
export const useRejectYardRequest = () =>
  useYardRequestAction(({ id, note }, token) => api.rejectYardRequest(id, note, token));
