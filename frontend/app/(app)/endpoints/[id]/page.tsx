import { Suspense } from "react";
import { EndpointDetail } from "@/components/EndpointDetail";

export default function EndpointPage() {
  return (
    <Suspense fallback={<div className="muted">Loading…</div>}>
      <EndpointDetail />
    </Suspense>
  );
}
