import { QueryClient } from '@tanstack/react-query';

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      // A 4xx will not succeed on retry.
      retry: (count, error) => !(error.status >= 400 && error.status < 500) && count < 2,
    },
  },
});
