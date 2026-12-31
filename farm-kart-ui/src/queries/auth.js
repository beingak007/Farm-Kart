import { useMutation } from '@tanstack/react-query';
import {
  login,
  register,
  forgotPassword,
  resetPassword,
  sendOtp,
  verifyOtp,
  oauthLogin,
} from '../api/client';

/**
 * TanStack Query mutations for the security-service auth endpoints
 * (api/client.js), mirroring queries/farmkart.js for the domain API.
 * Components pass per-call onSuccess/onError/onSettled to mutate().
 */

export const useLogin = () =>
  useMutation({ mutationFn: ({ username, password }) => login(username, password) });

export const useRegister = () =>
  useMutation({ mutationFn: register });

export const useForgotPassword = () =>
  useMutation({ mutationFn: (username) => forgotPassword(username) });

export const useResetPassword = () =>
  useMutation({ mutationFn: ({ username, otp, newPassword }) => resetPassword(username, otp, newPassword) });

export const useSendOtp = () =>
  useMutation({ mutationFn: (mobile) => sendOtp(mobile) });

export const useVerifyOtp = () =>
  useMutation({ mutationFn: ({ mobile, otp, role }) => verifyOtp(mobile, otp, role) });

export const useOauthLogin = () =>
  useMutation({ mutationFn: ({ provider, tokens, role }) => oauthLogin(provider, tokens, role) });
