"use client";

import Link from "next/link";
import { api } from "@/lib/api";
import { formatInterval, formatMs, formatPercent, timeAgo } from "@/lib/format";
import { usePolling } from "@/lib/usePolling";
import { ErrorBanner } from "./ErrorBanner";
import { StatCard } from "./StatCard";
import { StatusBadge } from "./StatusBadge";

export function Dashboard() {
  const { data, error } = usePolling(
    async () => {
      const [summary, endpoints] = await Promise.all([api.dashboard(), api.listEndpoints()]);
      return { summary, endpoints };
    },
    10_000,
  );

  if (!data) {
    return error ? <ErrorBanner error={error} /> : <div className="muted">Loading dashboard…</div>;
  }

  const { summary, endpoints } = data;
  const stats = new Map(summary.endpoints.map((e) => [e.endpointId, e]));
  const uptimeTone =
    summary.uptimePercent24h == null ? undefined : summary.uptimePercent24h >= 99 ? "good" : summary.uptimePercent24h >= 95 ? "warn" : "bad";

  return (
    <>
      <div className="page-head">
        <h1>Dashboard</h1>
        <Link href="/endpoints/new" className="btn btn-primary">
          + Add endpoint
        </Link>
      </div>
      <ErrorBanner error={error} />

      <section className="stats">
        <StatCard
          label="Healthy APIs"
          value={`${summary.up} / ${summary.activeEndpoints}`}
          hint={summary.down > 0 ? `${summary.down} down` : summary.unknown > 0 ? `${summary.unknown} pending` : "All good"}
          tone={summary.down > 0 ? "bad" : summary.activeEndpoints > 0 ? "good" : undefined}
        />
        <StatCard
          label="Open incidents"
          value={summary.openIncidents}
          hint={<Link href="/incidents">View incidents →</Link>}
          tone={summary.openIncidents > 0 ? "bad" : undefined}
        />
        <StatCard
          label="Avg latency (24h)"
          value={formatMs(summary.avgResponseMs24h)}
          hint={`p95 ${formatMs(summary.p95ResponseMs24h)}`}
        />
        <StatCard
          label="Uptime (24h)"
          value={formatPercent(summary.uptimePercent24h)}
          hint={`${summary.checks24h.toLocaleString()} checks`}
          tone={uptimeTone}
        />
      </section>

      <section className="card table-card">
        <div className="table-head">
          <h2>Endpoints</h2>
          <span className="muted small">Refreshes every 10s</span>
        </div>
        {endpoints.length === 0 ? (
          <div className="empty">
            <p>No endpoints yet.</p>
            <Link href="/endpoints/new" className="btn btn-primary">
              Monitor your first API
            </Link>
          </div>
        ) : (
          <div className="table-scroll">
            <table className="table">
              <thead>
                <tr>
                  <th>Status</th>
                  <th>Name</th>
                  <th className="hide-mobile">URL</th>
                  <th className="num">Last</th>
                  <th className="num">Avg 24h</th>
                  <th className="num">Uptime 24h</th>
                  <th className="hide-mobile">Checked</th>
                </tr>
              </thead>
              <tbody>
                {endpoints.map((e) => {
                  const s = stats.get(e.id);
                  return (
                    <tr key={e.id}>
                      <td>
                        <StatusBadge status={e.status} active={e.active} />
                      </td>
                      <td>
                        <Link href={`/endpoints/${e.id}`} className="strong">
                          {e.name}
                        </Link>
                        <div className="muted small">
                          {e.httpMethod} · every {formatInterval(e.intervalSeconds)}
                        </div>
                      </td>
                      <td className="hide-mobile mono truncate" title={e.url}>
                        {e.url}
                      </td>
                      <td className="num">{formatMs(e.lastResponseTimeMs)}</td>
                      <td className="num">{formatMs(s?.avgResponseMs24h)}</td>
                      <td className="num">{formatPercent(s?.uptimePercent24h)}</td>
                      <td className="hide-mobile muted">{timeAgo(e.lastCheckedAt)}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  );
}
