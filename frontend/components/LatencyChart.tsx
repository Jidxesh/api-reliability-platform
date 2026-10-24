"use client";

import {
  Area,
  Bar,
  CartesianGrid,
  ComposedChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import type { MetricsPoint } from "@/types/api";

function tick(iso: string, spanHours: number) {
  const d = new Date(iso);
  return spanHours > 48
    ? d.toLocaleDateString(undefined, { month: "short", day: "numeric" })
    : d.toLocaleTimeString(undefined, { hour: "2-digit", minute: "2-digit" });
}

export function LatencyChart({
  points,
  spanHours,
  from,
  to,
}: {
  points: MetricsPoint[];
  spanHours: number;
  from: string;
  to: string;
}) {
  if (points.length === 0) {
    return <div className="chart-empty muted">No checks in this window yet.</div>;
  }
  const data = points.map((p) => ({ ...p, t: new Date(p.bucket).getTime() }));
  return (
    <div className="chart">
      <ResponsiveContainer width="100%" height={260}>
        <ComposedChart data={data} margin={{ top: 8, right: 8, bottom: 0, left: 0 }}>
          <defs>
            <linearGradient id="lat" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="var(--accent)" stopOpacity={0.35} />
              <stop offset="100%" stopColor="var(--accent)" stopOpacity={0} />
            </linearGradient>
          </defs>
          <CartesianGrid stroke="var(--border)" vertical={false} />
          <XAxis
            dataKey="t"
            type="number"
            scale="time"
            domain={[new Date(from).getTime(), new Date(to).getTime()]}
            tickFormatter={(t) => tick(new Date(t).toISOString(), spanHours)}
            stroke="var(--muted)"
            fontSize={12}
            tickLine={false}
          />
          <YAxis
            yAxisId="ms"
            stroke="var(--muted)"
            fontSize={12}
            tickLine={false}
            axisLine={false}
            width={56}
            tickFormatter={(v) => `${v} ms`}
          />
          <YAxis yAxisId="fail" orientation="right" hide allowDecimals={false} />
          <Tooltip
            contentStyle={{
              background: "var(--surface)",
              border: "1px solid var(--border)",
              borderRadius: 8,
              color: "var(--text)",
            }}
            labelFormatter={(t) => new Date(Number(t)).toLocaleString()}
            formatter={(value, name) =>
              name === "Failures" ? [value, name] : [value == null ? "—" : `${value} ms`, name]
            }
          />
          <Bar yAxisId="fail" dataKey="failures" name="Failures" fill="var(--bad)" opacity={0.6} maxBarSize={8} minPointSize={2} />
          <Area
            yAxisId="ms"
            type="monotone"
            dataKey="avgResponseMs"
            name="Avg latency"
            stroke="var(--accent)"
            strokeWidth={2}
            fill="url(#lat)"
            connectNulls
            isAnimationActive={false}
          />
        </ComposedChart>
      </ResponsiveContainer>
    </div>
  );
}
