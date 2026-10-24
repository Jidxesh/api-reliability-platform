"use client";

import { useState } from "react";
import { CHECK_METHODS, type CheckMethod, type EndpointRequest } from "@/types/api";
import { ErrorBanner } from "./ErrorBanner";

const INTERVALS = [
  { value: 30, label: "30 seconds" },
  { value: 60, label: "1 minute" },
  { value: 300, label: "5 minutes" },
  { value: 900, label: "15 minutes" },
  { value: 3600, label: "1 hour" },
];

export const DEFAULT_ENDPOINT: EndpointRequest = {
  name: "",
  url: "https://",
  httpMethod: "GET",
  intervalSeconds: 60,
  timeoutMs: 5000,
  expectedStatus: "200",
  followRedirects: false,
  active: true,
};

export function EndpointForm({
  initial,
  submitLabel,
  onSubmit,
  onCancel,
}: {
  initial: EndpointRequest;
  submitLabel: string;
  onSubmit: (body: EndpointRequest) => Promise<void>;
  onCancel: () => void;
}) {
  const [form, setForm] = useState<EndpointRequest>(initial);
  const [error, setError] = useState<Error | null>(null);
  const [saving, setSaving] = useState(false);

  const set = <K extends keyof EndpointRequest>(key: K, value: EndpointRequest[K]) =>
    setForm((f) => ({ ...f, [key]: value }));

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      await onSubmit(form);
    } catch (err) {
      setError(err as Error);
      setSaving(false);
    }
  }

  const intervalOptions = INTERVALS.some((i) => i.value === form.intervalSeconds)
    ? INTERVALS
    : [...INTERVALS, { value: form.intervalSeconds, label: `${form.intervalSeconds} seconds` }];

  return (
    <form className="card form" onSubmit={submit}>
      <ErrorBanner error={error} />
      <label className="field">
        <span>Name</span>
        <input
          required
          maxLength={100}
          value={form.name}
          onChange={(e) => set("name", e.target.value)}
          placeholder="Products API"
        />
      </label>
      <div className="field-row">
        <label className="field" style={{ flex: "0 0 120px" }}>
          <span>Method</span>
          <select value={form.httpMethod} onChange={(e) => set("httpMethod", e.target.value as CheckMethod)}>
            {CHECK_METHODS.map((m) => (
              <option key={m}>{m}</option>
            ))}
          </select>
        </label>
        <label className="field grow">
          <span>URL</span>
          <input
            required
            type="url"
            maxLength={2048}
            value={form.url}
            onChange={(e) => set("url", e.target.value)}
            placeholder="https://example.com/api/health"
          />
        </label>
      </div>
      <div className="field-row">
        <label className="field">
          <span>Check every</span>
          <select value={form.intervalSeconds} onChange={(e) => set("intervalSeconds", Number(e.target.value))}>
            {intervalOptions.map((i) => (
              <option key={i.value} value={i.value}>
                {i.label}
              </option>
            ))}
          </select>
        </label>
        <label className="field">
          <span>Timeout (ms)</span>
          <input
            type="number"
            min={100}
            max={30000}
            step={100}
            value={form.timeoutMs}
            onChange={(e) => set("timeoutMs", Number(e.target.value))}
          />
        </label>
        <label className="field">
          <span>Expected status</span>
          <input
            required
            maxLength={100}
            value={form.expectedStatus}
            onChange={(e) => set("expectedStatus", e.target.value)}
            placeholder="200"
            list="status-presets"
          />
          <datalist id="status-presets">
            <option value="200" />
            <option value="2xx" />
            <option value="200-399" />
            <option value="200,204" />
          </datalist>
          <small className="muted">A code, class or list: 200 · 2xx · 200-299 · 200,204</small>
        </label>
      </div>
      <label className="checkbox">
        <input
          type="checkbox"
          checked={form.followRedirects ?? false}
          onChange={(e) => set("followRedirects", e.target.checked)}
        />
        Follow redirects
        <span className="muted small">(up to 5 hops; each hop must also be a public address)</span>
      </label>
      <label className="checkbox">
        <input type="checkbox" checked={form.active ?? true} onChange={(e) => set("active", e.target.checked)} />
        Monitoring enabled
      </label>
      <p className="muted small">
        Only public http(s) URLs are allowed. Without “Follow redirects”, the expected status must match the first
        response (e.g. a 301/302).
      </p>
      <div className="actions">
        <button type="button" className="btn btn-ghost" onClick={onCancel}>
          Cancel
        </button>
        <button type="submit" className="btn btn-primary" disabled={saving}>
          {saving ? "Saving…" : submitLabel}
        </button>
      </div>
    </form>
  );
}
