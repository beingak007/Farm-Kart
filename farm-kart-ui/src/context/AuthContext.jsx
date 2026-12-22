import { createContext, useContext, useEffect, useMemo, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { UNAUTHORIZED_EVENT } from '../api/farmkart';

const AuthContext = createContext(null);

const STORAGE_KEY = 'farmkart_auth';

function loadStored() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }) {
  const [auth, setAuth] = useState(loadStored);
  const queryClient = useQueryClient();

  useEffect(() => {
    const expire = () => {
      localStorage.removeItem(STORAGE_KEY);
      queryClient.clear();
      setAuth(null);
    };
    window.addEventListener(UNAUTHORIZED_EVENT, expire);
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, expire);
  }, [queryClient]);

  const value = useMemo(
    () => ({
      auth,
      isAuthenticated: Boolean(auth?.accessToken),
      loginSuccess: (data) => {
        const payload = {
          accessToken: data.accessToken,
          refreshToken: data.refreshToken,
          userId: data.userId,
          role: data.role,
        };
        localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
        setAuth(payload);
      },
      logout: () => {
        localStorage.removeItem(STORAGE_KEY);
        // cached data belongs to the signed-out user
        queryClient.clear();
        setAuth(null);
      },
    }),
    [auth, queryClient]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
