import { trackLoading } from './loadingTracker';
import { ApiClientError, parseApiResponse } from './errors';

export { ApiClientError };

const API_BASE = '/farm-kart/api/v1';
// Authentication lives in the standalone security-service microservice.
const SECURITY_API_BASE = '/security-service/api/v1';

async function request(path, options = {}) {
  trackLoading(true);
  try {
    const response = await fetch(`${API_BASE}${path}`, options);
    const json = await parseApiResponse(response);
    return json.data;
  } finally {
    trackLoading(false);
  }
}

async function securityRequest(path, options = {}) {
  trackLoading(true);
  try {
    const response = await fetch(`${SECURITY_API_BASE}${path}`, options);
    const json = await parseApiResponse(response);
    return json.data;
  } finally {
    trackLoading(false);
  }
}

async function fetchWithLoading(url, options = {}) {
  trackLoading(true);
  try {
    const response = await fetch(url, options);
    const json = await parseApiResponse(response);
    return json.data;
  } finally {
    trackLoading(false);
  }
}

export async function login(username, password) {
  return securityRequest('/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
}

export async function forgotPassword(username) {
  return securityRequest('/auth/forgot-password', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username }),
  });
}

export async function resetPassword(username, otp, newPassword) {
  return securityRequest('/auth/reset-password', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, otp, newPassword }),
  });
}

/** Registers and signs in (the backend answers with tokens). */
export async function register({ name, email, mobile, role, password }) {
  return securityRequest('/auth/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name, email, mobile, role, password }),
  });
}

/** `role` only matters when this login creates the account; existing accounts keep theirs. */
export async function oauthLogin(provider, { idToken, accessToken }, role) {
  return securityRequest('/auth/oauth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ provider, idToken, accessToken, role }),
  });
}

/** `role` only matters when this number is new; existing accounts keep theirs. */
export async function verifyOtp(mobile, otp, role) {
  return securityRequest('/auth/verify-otp', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ mobile, otp, role }),
  });
}

export async function sendOtp(mobile) {
  return securityRequest('/auth/send-otp', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ mobile }),
  });
}

export async function uploadSheet(userId, file, token) {
  const formData = new FormData();
  formData.append('file', file);

  return fetchWithLoading(`${API_BASE}/sheets/upload`, {
    method: 'POST',
    headers: {
      'X-User-Id': String(userId),
      Authorization: token ? `Bearer ${token}` : '',
    },
    body: formData,
  });
}

export async function listSheets(userId, token) {
  return fetchWithLoading(`${API_BASE}/sheets`, {
    headers: {
      'X-User-Id': String(userId),
      Authorization: token ? `Bearer ${token}` : '',
    },
  });
}

export async function getSheetStatus(uploadId, token) {
  return fetchWithLoading(`${API_BASE}/sheets/${uploadId}/status`, {
    headers: { Authorization: token ? `Bearer ${token}` : '' },
  });
}

/**
 * Upload an image or video to S3 via the backend.
 * @param {string} contextId  - e.g. product ID
 * @param {string} mediaType  - PRODUCT_IMAGE | PRODUCT_VIDEO | KYC_DOCUMENT
 */
export async function uploadMedia(userId, contextId, mediaType, file, token) {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('contextId', String(contextId));
  formData.append('mediaType', mediaType);

  return fetchWithLoading(`${API_BASE}/media/upload`, {
    method: 'POST',
    headers: {
      'X-User-Id': String(userId),
      Authorization: token ? `Bearer ${token}` : '',
    },
    body: formData,
  });
}
