"use client";
import React, {
  createContext,
  useContext,
  useEffect,
  useState,
  ReactNode,
} from "react";
import { useRouter } from "next/navigation";
import apiClient, { SESSION_EXPIRED_EVENT } from "@/lib/api/apiClient";
import { homeForRole } from "@/lib/dashboard/roleDashboard";

export type Role =
  | "SUPER_ADMIN"
  | "MANAGER"
  | "SUPERVISOR"
  | "STOREKEEPER"
  | "INVENTORY_STAFF"
  | "CASHIER"
  | "ACCOUNTANT"
  | "HR"
  | "MANUFACTURING";

export interface AuthUser {
  id: number;
  username: string;
  email: string;
  fullName: string;
  role: Role;
  permissions: string[];
  /** The user's assigned warehouse name (free-text label, may be null/undefined). */
  warehouse?: string;
}

interface AuthContextProps {
  user: AuthUser | null;
  login: (identifier: string, password: string) => Promise<void>;
  logout: () => void;
  isLoading: boolean;
  hasPermission: (permission: string) => boolean;
}

export const LOGOUT_EVENT = "stockflow:logout";

const AuthContext = createContext<AuthContextProps | undefined>(undefined);

export const AuthProvider = ({ children }: { children: ReactNode }) => {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const router = useRouter();

  useEffect(() => {
    try {
      const token = localStorage.getItem("auth_token");
      const stored = localStorage.getItem("auth_user");

      // Require BOTH the token and the cached user object.
      // If either one is missing, treat the session as invalid —
      // otherwise the UI can render as "logged in" (stale auth_user)
      // while every API call goes out with no Authorization header,
      // which is what was causing the 403s on every page.
      if (token && stored) {
        setUser(JSON.parse(stored) as AuthUser);
      } else {
        localStorage.removeItem("auth_token");
        localStorage.removeItem("auth_user");
        setUser(null);
      }
    } catch {
      localStorage.removeItem("auth_token");
      localStorage.removeItem("auth_user");
      setUser(null);
    } finally {
      setIsLoading(false);
    }
  }, []);

  // The API client clears the stored token on any 401 and broadcasts this
  // event. Without a listener the in-memory user stayed populated, so the
  // dashboard layout kept rendering "authenticated" pages with no token —
  // every following request failed again, producing a 401 storm (~501
  // requests in the browser waterfall). Clear the session exactly once and
  // soft-navigate to the login page.
  useEffect(() => {
    const handleSessionExpired = () => {
      try {
        const stored = localStorage.getItem('auth_user');
        const previous = stored ? (JSON.parse(stored) as { id?: number }) : null;
        if (previous?.id != null) {
          localStorage.removeItem(`stockflow_branch_${previous.id}`);
        }
      } catch {
        // A malformed profile must not block session cleanup.
      }
      // The interceptor normally clears these first; do it here as well so a
      // manually dispatched expiry (or a future interceptor change) cannot
      // leave a stale token that keeps sending rejected requests.
      localStorage.removeItem("auth_token");
      localStorage.removeItem("auth_user");
      setUser(null);
      setIsLoading(false);
      if (window.location.pathname !== '/login') {
        router.push('/login');
      }
    };

    window.addEventListener(SESSION_EXPIRED_EVENT, handleSessionExpired);
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, handleSessionExpired);
  }, [router]);

  const login = async (identifier: string, password: string): Promise<void> => {
    const response = await apiClient.post("/auth/login", {
      identifier,
      password,
    });
    // AuthController returns AuthResponse directly; also support ApiResponse wrapper
    const data = response.data?.data ?? response.data;
    if (!data?.token) {
      throw new Error(
        response.data?.message || "Login failed: no token received",
      );
    }

    localStorage.setItem("auth_token", data.token);

    const loggedIn: AuthUser = {
      id: data.id,
      username: data.username,
      email: data.email,
      fullName: data.name,
      role: data.role as Role,
      permissions: data.permissions ?? [],
      warehouse: data.warehouse ?? undefined,
    };
    setUser(loggedIn);
    localStorage.setItem("auth_user", JSON.stringify(loggedIn));
    // Land on the page that answers this person's question first. Every role
    // currently shares the dashboard, but the mapping is the single place that
    // would change if a role ever needs its own landing page, rather than a
    // role name being sprinkled through the login handler.
    router.push(homeForRole(loggedIn.role));
  };

  const logout = () => {
    try {
      const stored = localStorage.getItem("auth_user");
      const previous = stored ? (JSON.parse(stored) as { id?: number }) : null;
      if (previous?.id != null) {
        localStorage.removeItem(`stockflow_branch_${previous.id}`);
      }
    } catch {
      // Ignore a malformed cached profile; the token is still cleared below.
    }
    setUser(null);
    localStorage.removeItem("auth_token");
    localStorage.removeItem("auth_user");
    window.dispatchEvent(new CustomEvent(LOGOUT_EVENT));
    router.push("/login");
  };

  const hasPermission = (permission: string): boolean => {
    if (!user) return false;
    if (user.role === "SUPER_ADMIN") return true;
    return user.permissions.includes(permission);
  };

  return (
    <AuthContext.Provider
      value={{ user, login, logout, isLoading, hasPermission }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = (): AuthContextProps => {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used within AuthProvider");
  return ctx;
};
