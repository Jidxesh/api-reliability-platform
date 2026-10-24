// Mirrors the backend DTOs in dev.jidnesh.arp.*.dto.

export type EndpointStatus = "UP" | "DOWN" | "UNKNOWN";
export type CheckMethod = "GET" | "HEAD" | "POST" | "PUT" | "PATCH" | "DELETE" | "OPTIONS";
export const CHECK_METHODS: CheckMethod[] = ["GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"];

export interface UserInfo {
  id: string;
  name: string;
  email: string;
}

export interface AuthResponse {
  token: string;
  expiresInSeconds: number;
  user: UserInfo;
}

export interface Endpoint {
  id: string;
  name: string;
  url: string;
  httpMethod: CheckMethod;
  intervalSeconds: number;
  timeoutMs: number;
  /** e.g. "200", "2xx", "200-299", "200,204" */
  expectedStatus: string;
  followRedirects: boolean;
  active: boolean;
  status: EndpointStatus;
  lastResponseTimeMs: number | null;
  lastStatusCode: number | null;
  lastError: string | null;
  lastCheckedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface EndpointRequest {
  name: string;
  url: string;
  httpMethod: CheckMethod;
  intervalSeconds: number;
  timeoutMs: number;
  expectedStatus: string;
  followRedirects?: boolean;
  active?: boolean;
}

export interface MetricsSummary {
  checks: number;
  failures: number;
  uptimePercent: number | null;
  avgResponseMs: number | null;
  p95ResponseMs: number | null;
}

export interface MetricsPoint {
  bucket: string;
  checks: number;
  failures: number;
  avgResponseMs: number | null;
  maxResponseMs: number | null;
}

export interface CheckResult {
  checkedAt: string;
  status: EndpointStatus;
  responseTimeMs: number | null;
  statusCode: number | null;
  error: string | null;
}

export interface Metrics {
  endpointId: string;
  from: string;
  to: string;
  bucketSeconds: number;
  summary: MetricsSummary;
  series: MetricsPoint[];
  recent: CheckResult[];
}

export type IncidentStatus = "OPEN" | "RESOLVED";

export interface Incident {
  id: string;
  endpointId: string;
  endpointName: string;
  endpointUrl: string;
  status: IncidentStatus;
  startedAt: string;
  resolvedAt: string | null;
  failureReason: string | null;
  resolution: "AUTO" | "MANUAL" | null;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface DashboardSummary {
  totalEndpoints: number;
  activeEndpoints: number;
  up: number;
  down: number;
  unknown: number;
  openIncidents: number;
  checks24h: number;
  uptimePercent24h: number | null;
  avgResponseMs24h: number | null;
  p95ResponseMs24h: number | null;
  endpoints: {
    endpoint: Endpoint;
    uptimePercent24h: number | null;
    avgResponseMs24h: number | null;
    checks24h: number;
  }[];
}

export interface Settings {
  webhookUrl: string | null;
}

/** RFC 9457 problem detail returned by the API on errors. */
export interface Problem {
  title?: string;
  status?: number;
  detail?: string;
  errors?: Record<string, string>;
}
