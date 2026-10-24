import type { EndpointStatus } from "@/types/api";

const LABEL: Record<EndpointStatus | "PAUSED", string> = {
  UP: "Up",
  DOWN: "Down",
  UNKNOWN: "Pending",
  PAUSED: "Paused",
};

export function StatusBadge({ status, active = true }: { status: EndpointStatus; active?: boolean }) {
  const key = active ? status : "PAUSED";
  return (
    <span className={`badge badge-${key.toLowerCase()}`}>
      <span className="dot" aria-hidden />
      {LABEL[key]}
    </span>
  );
}
