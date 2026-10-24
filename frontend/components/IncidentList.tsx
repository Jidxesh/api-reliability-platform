"use client";

import Link from "next/link";
import { useState } from "react";
import { api } from "@/lib/api";
import { duration, formatDateTime } from "@/lib/format";
import { usePolling } from "@/lib/usePolling";
import type { IncidentStatus } from "@/types/api";
import { ErrorBanner } from "./ErrorBanner";

const FILTERS: { value: IncidentStatus | undefined; label: string }[] = [
  { value: "OPEN", label: "Open" },
  { value: "RESOLVED", label: "Resolved" },
  { value: undefined, label: "All" },
];

export function IncidentList() {
  const [status, setStatus] = useState<IncidentStatus | undefined>("OPEN");
  const [page, setPage] = useState(0);
  const [actionError, setActionError] = useState<Error | null>(null);
  const { data, error, refresh } = usePolling(() => api.incidents({ status, page, size: 20 }), 10_000, [
    status,
    page,
  ]);

  async function resolve(id: string) {
    setActionError(null);
    try {
      await api.resolveIncident(id);
      await refresh();
    } catch (err) {
      setActionError(err as Error);
    }
  }

  return (
    <>
      <div className="page-head">
        <h1>Incidents</h1>
      </div>
      <div className="segmented" role="tablist" aria-label="Incident status">
        {FILTERS.map((f) => (
          <button
            key={f.label}
            role="tab"
            aria-selected={status === f.value}
            className={status === f.value ? "seg active" : "seg"}
            onClick={() => {
              setStatus(f.value);
              setPage(0);
            }}
          >
            {f.label}
          </button>
        ))}
      </div>
      <ErrorBanner error={actionError ?? error} />

      <section className="card table-card">
        {!data ? (
          <p className="empty muted">Loading…</p>
        ) : data.items.length === 0 ? (
          <p className="empty muted">
            {status === "OPEN" ? "No open incidents. Everything is up." : "No incidents found."}
          </p>
        ) : (
          <div className="table-scroll">
            <table className="table">
              <thead>
                <tr>
                  <th>Endpoint</th>
                  <th>Status</th>
                  <th>Started</th>
                  <th>Duration</th>
                  <th className="hide-mobile">Reason</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {data.items.map((i) => (
                  <tr key={i.id}>
                    <td>
                      <Link href={`/endpoints/${i.endpointId}`} className="strong">
                        {i.endpointName}
                      </Link>
                      <div className="muted small mono truncate" title={i.endpointUrl}>
                        {i.endpointUrl}
                      </div>
                    </td>
                    <td>
                      <span className={`badge badge-${i.status === "OPEN" ? "down" : "up"}`}>
                        <span className="dot" aria-hidden />
                        {i.status === "OPEN" ? "Open" : i.resolution === "MANUAL" ? "Resolved manually" : "Resolved"}
                      </span>
                    </td>
                    <td>{formatDateTime(i.startedAt)}</td>
                    <td>{duration(i.startedAt, i.resolvedAt)}</td>
                    <td className="hide-mobile muted">{i.failureReason ?? "—"}</td>
                    <td className="num">
                      {i.status === "OPEN" && (
                        <button className="btn btn-ghost btn-sm" onClick={() => resolve(i.id)}>
                          Resolve
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {data && data.totalPages > 1 && (
          <div className="pager">
            <button className="btn btn-ghost btn-sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
              ← Newer
            </button>
            <span className="muted small">
              Page {page + 1} of {data.totalPages}
            </span>
            <button
              className="btn btn-ghost btn-sm"
              disabled={page + 1 >= data.totalPages}
              onClick={() => setPage((p) => p + 1)}
            >
              Older →
            </button>
          </div>
        )}
      </section>
    </>
  );
}
