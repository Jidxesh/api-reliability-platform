import type { CheckResult } from "@/types/api";
import { formatDateTime, formatMs } from "@/lib/format";

/** Most recent checks as a strip of ticks, oldest on the left. */
export function UptimeBar({ results }: { results: CheckResult[] }) {
  const ordered = [...results].reverse();
  return (
    <div className="uptime-bar" aria-label="Recent checks">
      {ordered.map((r) => (
        <span
          key={r.checkedAt}
          className={`tick tick-${r.status.toLowerCase()}`}
          title={`${formatDateTime(r.checkedAt)} · ${r.status} · ${formatMs(r.responseTimeMs)}${
            r.error ? ` · ${r.error}` : ""
          }`}
        />
      ))}
    </div>
  );
}
