import type {
  AuthResponse,
  DashboardSummary,
  Endpoint,
  EndpointRequest,
  Incident,
  IncidentStatus,
  Metrics,
  Page,
  Problem,
  Settings,
  UserInfo,
} from "@/types/api";

const BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";
const TOKEN_KEY = "arp.token";

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly problem: Problem,
  ) {
    super(problem.detail ?? problem.title ?? `Request failed (${status})`);
  }
}

export const tokenStore = {
  get(): string | null {
    try {
      return window.localStorage.getItem(TOKEN_KEY);
    } catch {
      return null;
    }
  },
  set(token: string) {
    try {
      window.localStorage.setItem(TOKEN_KEY, token);
    } catch {
      /* storage unavailable: session lasts until reload */
    }
  },
  clear() {
    try {
      window.localStorage.removeItem(TOKEN_KEY);
    } catch {
      /* ignore */
    }
  },
};

/** Invoked on any 401 so the app can drop the session and route to /login. */
let onUnauthorized: (() => void) | null = null;
export function setUnauthorizedHandler(handler: (() => void) | null) {
  onUnauthorized = handler;
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  const token = tokenStore.get();
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (init.body) headers.set("Content-Type", "application/json");

  let res: Response;
  try {
    res = await fetch(`${BASE_URL}${path}`, { ...init, headers });
  } catch {
    throw new ApiError(0, { detail: "Cannot reach the API. Is the backend running?" });
  }

  if (res.status === 401 && token) {
    onUnauthorized?.();
  }
  if (!res.ok) {
    let problem: Problem = { status: res.status };
    try {
      problem = await res.json();
    } catch {
      /* empty or non-JSON body */
    }
    throw new ApiError(res.status, problem);
  }
  if (res.status === 204) return undefined as T;
  return res.json() as Promise<T>;
}

const json = (body: unknown) => JSON.stringify(body);

export const api = {
  register: (name: string, email: string, password: string) =>
    request<AuthResponse>("/api/auth/register", { method: "POST", body: json({ name, email, password }) }),
  login: (email: string, password: string) =>
    request<AuthResponse>("/api/auth/login", { method: "POST", body: json({ email, password }) }),
  me: () => request<UserInfo>("/api/auth/me"),

  listEndpoints: () => request<Endpoint[]>("/api/endpoints"),
  getEndpoint: (id: string) => request<Endpoint>(`/api/endpoints/${id}`),
  createEndpoint: (body: EndpointRequest) =>
    request<Endpoint>("/api/endpoints", { method: "POST", body: json(body) }),
  updateEndpoint: (id: string, body: EndpointRequest) =>
    request<Endpoint>(`/api/endpoints/${id}`, { method: "PUT", body: json(body) }),
  deleteEndpoint: (id: string) => request<void>(`/api/endpoints/${id}`, { method: "DELETE" }),
  checkNow: (id: string) => request<void>(`/api/endpoints/${id}/check`, { method: "POST" }),
  metrics: (id: string, hours: number) => request<Metrics>(`/api/endpoints/${id}/metrics?hours=${hours}`),

  incidents: (params: { status?: IncidentStatus; endpointId?: string; page?: number; size?: number }) => {
    const q = new URLSearchParams();
    if (params.status) q.set("status", params.status);
    if (params.endpointId) q.set("endpointId", params.endpointId);
    q.set("page", String(params.page ?? 0));
    q.set("size", String(params.size ?? 20));
    return request<Page<Incident>>(`/api/incidents?${q}`);
  },
  resolveIncident: (id: string) => request<void>(`/api/incidents/${id}/resolve`, { method: "POST" }),

  dashboard: () => request<DashboardSummary>("/api/dashboard/summary"),

  settings: () => request<Settings>("/api/settings"),
  updateSettings: (body: Settings) => request<Settings>("/api/settings", { method: "PUT", body: json(body) }),
  testWebhook: () => request<void>("/api/settings/webhook/test", { method: "POST" }),
};
