"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import { api, setUnauthorizedHandler, tokenStore } from "@/lib/api";
import type { AuthResponse, UserInfo } from "@/types/api";

type AuthState =
  | { status: "loading" }
  | { status: "anonymous" }
  | { status: "authenticated"; user: UserInfo };

interface AuthContextValue {
  state: AuthState;
  signIn: (res: AuthResponse) => void;
  signOut: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const router = useRouter();
  const [state, setState] = useState<AuthState>({ status: "loading" });

  const signOut = useCallback(() => {
    tokenStore.clear();
    setState({ status: "anonymous" });
    router.replace("/login");
  }, [router]);

  const signIn = useCallback((res: AuthResponse) => {
    tokenStore.set(res.token);
    setState({ status: "authenticated", user: res.user });
  }, []);

  useEffect(() => {
    setUnauthorizedHandler(signOut);
    return () => setUnauthorizedHandler(null);
  }, [signOut]);

  useEffect(() => {
    // Token lives in localStorage, so the session can only be restored on the client.
    const restore: Promise<AuthState> = tokenStore.get()
      ? api.me().then(
          (user) => ({ status: "authenticated", user }),
          () => {
            tokenStore.clear();
            return { status: "anonymous" };
          },
        )
      : Promise.resolve({ status: "anonymous" });
    void restore.then(setState);
  }, []);

  const value = useMemo(() => ({ state, signIn, signOut }), [state, signIn, signOut]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside <AuthProvider>");
  return ctx;
}
