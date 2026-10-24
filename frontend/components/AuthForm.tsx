"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { api } from "@/lib/api";
import { useAuth } from "./AuthProvider";
import { ErrorBanner } from "./ErrorBanner";

export function AuthForm({ mode }: { mode: "login" | "register" }) {
  const { state, signIn } = useAuth();
  const router = useRouter();
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<Error | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (state.status === "authenticated") router.replace("/");
  }, [state.status, router]);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const res = mode === "login" ? await api.login(email, password) : await api.register(name, email, password);
      signIn(res);
      router.replace("/");
    } catch (err) {
      setError(err as Error);
      setBusy(false);
    }
  }

  const isLogin = mode === "login";
  return (
    <form className="card auth-card form" onSubmit={submit}>
      <h1>{isLogin ? "Sign in" : "Create an account"}</h1>
      <ErrorBanner error={error} />
      {!isLogin && (
        <label className="field">
          <span>Name</span>
          <input required maxLength={100} value={name} onChange={(e) => setName(e.target.value)} autoComplete="name" />
        </label>
      )}
      <label className="field">
        <span>Email</span>
        <input
          required
          type="email"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          autoComplete="email"
        />
      </label>
      <label className="field">
        <span>Password</span>
        <input
          required
          type="password"
          minLength={isLogin ? undefined : 8}
          maxLength={72}
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          autoComplete={isLogin ? "current-password" : "new-password"}
        />
        {!isLogin && <small className="muted">At least 8 characters.</small>}
      </label>
      <button type="submit" className="btn btn-primary block" disabled={busy}>
        {busy ? "Please wait…" : isLogin ? "Sign in" : "Create account"}
      </button>
      <p className="muted small center">
        {isLogin ? (
          <>
            No account? <Link href="/register">Create one</Link>
          </>
        ) : (
          <>
            Already registered? <Link href="/login">Sign in</Link>
          </>
        )}
      </p>
    </form>
  );
}
