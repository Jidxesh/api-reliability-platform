"use client";

import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useState } from "react";
import { api } from "@/lib/api";
import { duration, formatDateTime, formatInterval, formatMs, formatPercent, timeAgo } from "@/lib/format";
import { usePolling } from "@/lib/usePolling";
import { ErrorBanner } from "./ErrorBanner";
import { LatencyChart } from "./LatencyChart";
import { StatCard } from "./StatCard";
import { StatusBadge } from "./StatusBadge";
import { UptimeBar } from "./UptimeBar";

const WINDOWS = [
  { hours: 1, label: "1h" },
  { hours: 24, label: "24h" },
  { hours: 168, label: "7d" },
  { hours: 720, label: "30d" },
];

export function EndpointDetail() {
  const { id } = useParams<{ id: string }>();
  const router = useRouter();
  const [hours, setHours] = useState(24);
  const [actionError, setActionError] = useState<Error | null>(null);
  const [checking, setChecking] = useState(false);

  const { data, error, refresh } = usePolling(
    async () => {
      const [endpoint, metrics, incidents] = await Promise.all([
        api.getEndpoint(id),
        api.metrics(id, hours),
        api.incidents({ endpointId: id, size: 10 }),
      ]);
      return { endpoint, metrics, incidents };
    },
    10_000,
    [id, hours],
  );

  if (!data) {
    if (error) {
      return (
        <>
          <ErrorBanner error={error} />
          <Link href="/">← Back to dashboard</Link>
        </>
      );
    }
    return <div className="muted">Loading…</div>;
  }

  const { endpoint: e, metrics: m, incidents } = data;

  async function toggleActive() {
    setActionError(null);
    try {
      await api.updateEndpoint(e.id, {
        name: e.name,
        url: e.url,
        httpMethod: e.httpMethod,
        intervalSeconds: e.intervalSeconds,
        timeoutMs: e.timeoutMs,
        expectedStatus: e.expectedStatus,
        followRedirects: e.followRedirects,
        active: !e.active,
      });
      await refresh();
    } catch (err) {
      setActionError(err as Error);
    }
  }

  async function checkNow() {
    setActionError(null);
    setChecking(true);
    const before = e.lastCheckedAt;
    try {
      await api.checkNow(e.id);
      // The worker picks it up within a couple of seconds; poll briefly for the new result.
      for (let i = 0; i < 10; i++) {
        await new Promise((r) => setTimeout(r, 1000));
        const latest = await api.getEndpoint(e.id);
        if (latest.lastCheckedAt !== before) break;
      }
      await refresh();
    } catch (err) {
      setActionError(err as Error);
    } finally {
      setChecking(false);
    }
  }

  async function remove() {
    if (!window.confirm(`Delete “${e.name}” and all of its history? This cannot be undone.`)) return;
    try {
      await api.deleteEndpoint(e.id);
      router.replace("/");
    } catch (err) {
      setActionError(err as Error);
    }
  }

  return (
    <>
      <div className="page-head">
        <div>
          <Link href="/" className="muted small">
            ← Dashboard
          </Link>
          <h1 className="with-badge">
            {e.name} <StatusBadge status={e.status} active={e.active} />
          </h1>
          <div className="mono muted small break">
            {e.httpMethod} {e.url}
          </div>
          <div className="muted small">
            Every {formatInterval(e.intervalSeconds)} · timeout {e.timeoutMs} ms · expects {e.expectedStatus}
            {e.followRedirects && " · follows redirects"} · last checked {timeAgo(e.lastCheckedAt)}
            {e.lastError && <span className="tone-bad"> · {e.lastError}</span>}
          </div>
        </div>
        <div className="actions">
          <button
            className="btn btn-primary"
            onClick={checkNow}
            disabled={checking || !e.active}
            title={e.active ? "Run a check right now" : "Resume monitoring to run checks"}
          >
            {checking ? "Checking…" : "Check now"}
          </button>
          <button className="btn btn-ghost" onClick={toggleActive}>
            {e.active ? "Pause" : "Resume"}
          </button>
          <Link href={`/endpoints/${e.id}/edit`} className="btn btn-ghost">
            Edit
          </Link>
          <button className="btn btn-danger" onClick={remove}>
            Delete
          </button>
        </div>
      </div>
      <ErrorBanner error={actionError ?? error} />

      <div className="segmented" role="tablist" aria-label="Time window">
        {WINDOWS.map((w) => (
          <button
            key={w.hours}
            role="tab"
            aria-selected={hours === w.hours}
            className={hours === w.hours ? "seg active" : "seg"}
            onClick={() => setHours(w.hours)}
          >
            {w.label}
          </button>
        ))}
      </div>

      <section className="stats">
        <StatCard label="Uptime" value={formatPercent(m.summary.uptimePercent)} hint={`${m.summary.checks} checks`} />
        <StatCard label="Avg latency" value={formatMs(m.summary.avgResponseMs)} />
        <StatCard label="p95 latency" value={formatMs(m.summary.p95ResponseMs)} />
        <StatCard
          label="Failures"
          value={m.summary.failures}
          tone={m.summary.failures > 0 ? "bad" : undefined}
        />
      </section>

      <section className="card">
        <h2>Response time</h2>
        <LatencyChart points={m.series} spanHours={hours} from={m.from} to={m.to} />
      </section>

      <section className="card">
        <h2>Last {m.recent.length} checks</h2>
        {m.recent.length === 0 ? <p className="muted">Waiting for the first check…</p> : <UptimeBar results={m.recent} />}
      </section>

      <section className="card table-card">
        <div className="table-head">
          <h2>Incidents</h2>
          <Link href="/incidents" className="small">
            All incidents →
          </Link>
        </div>
        {incidents.items.length === 0 ? (
          <p className="empty muted">No incidents recorded.</p>
        ) : (
          <div className="table-scroll">
            <table className="table">
              <thead>
                <tr>
                  <th>Status</th>
                  <th>Started</th>
                  <th>Duration</th>
                  <th>Reason</th>
                </tr>
              </thead>
              <tbody>
                {incidents.items.map((i) => (
                  <tr key={i.id}>
                    <td>
                      <span className={`badge badge-${i.status === "OPEN" ? "down" : "up"}`}>
                        <span className="dot" aria-hidden />
                        {i.status === "OPEN" ? "Open" : "Resolved"}
                      </span>
                    </td>
                    <td>{formatDateTime(i.startedAt)}</td>
                    <td>{duration(i.startedAt, i.resolvedAt)}</td>
                    <td className="muted">{i.failureReason ?? "—"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  );
}
