import axios from "axios";
import type { ApiErrorBody } from "./types";

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080/api";
const TOKEN_KEY = "careeros_token";
export const USER_KEY = "careeros_user";

export const apiClient = axios.create({ baseURL: API_BASE_URL });

apiClient.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// If a request that carried a token comes back 401, the token is expired or
// invalid — clear the stale session and send the user back to login instead
// of leaving the app looking "logged in" while every call silently fails.
apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      const hadToken = Boolean((error.config?.headers as Record<string, string> | undefined)?.Authorization);
      if (hadToken) {
        clearSession();
        if (window.location.pathname !== "/login" && window.location.pathname !== "/register") {
          window.location.href = "/login";
        }
      }
    }
    return Promise.reject(error);
  }
);

export function setAuthToken(token: string | null) {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_KEY);
  }
}

export function getAuthToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function clearSession() {
  setAuthToken(null);
  localStorage.removeItem(USER_KEY);
}

export function extractErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const body = error.response?.data as ApiErrorBody | undefined;
    if (body?.message) {
      if (body.details && body.details.length > 0) {
        return `${body.message}: ${body.details.join("; ")}`;
      }
      return body.message;
    }
    if (error.code === "ERR_NETWORK") {
      return "Could not reach the CareerOS server. Is the backend running?";
    }
  }
  return "Something unexpected went wrong. Please try again.";
}
