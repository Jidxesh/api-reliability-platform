import { Suspense } from "react";
import { EditEndpoint } from "@/components/EditEndpoint";

export default function EditEndpointPage() {
  return (
    <Suspense fallback={<div className="muted">Loading…</div>}>
      <EditEndpoint />
    </Suspense>
  );
}
