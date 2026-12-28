import { createContext, useContext, useState, type ReactNode } from "react";
import { clearSession, getAuthToken, setAuthToken, USER_KEY } from "../api/client";
import { authApi } from "../api/endpoints";

interface AuthUser {
  userId: string;
  email: string;
  fullName: string;
}

interface AuthContextValue {
  user: AuthUser | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (email: string, password: string, fullName: string) => Promise<void>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

/** A corrupted or hand-edited localStorage entry must not crash the whole app on load. */
function restoreUser(): AuthUser | null {
  const storedUser = localStorage.getItem(USER_KEY);
  if (!getAuthToken() || !storedUser) return null;
  try {
    return JSON.parse(storedUser) as AuthUser;
  } catch {
    clearSession();
    return null;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  // Restored synchronously from localStorage on first render, so there is no loading flash.
  const [user, setUser] = useState<AuthUser | null>(restoreUser);
  const loading = false;

  function persist(response: { token: string; userId: string; email: string; fullName: string }) {
    setAuthToken(response.token);
    const authUser = { userId: response.userId, email: response.email, fullName: response.fullName };
    localStorage.setItem(USER_KEY, JSON.stringify(authUser));
    setUser(authUser);
  }

  async function login(email: string, password: string) {
    const response = await authApi.login(email, password);
    persist(response);
  }

  async function register(email: string, password: string, fullName: string) {
    const response = await authApi.register(email, password, fullName);
    persist(response);
  }

  function logout() {
    clearSession();
    setUser(null);
  }

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout }}>{children}</AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used within an AuthProvider");
  return ctx;
}
