"use client";

import { useParams, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { api } from "@/lib/api";
import type { Endpoint } from "@/types/api";
import { EndpointForm } from "./EndpointForm";
import { ErrorBanner } from "./ErrorBanner";

export function EditEndpoint() {
  const { id } = useParams<{ id: string }>();
  const router = useRouter();
  const [endpoint, setEndpoint] = useState<Endpoint | null>(null);
  const [error, setError] = useState<Error | null>(null);

  useEffect(() => {
    api.getEndpoint(id).then(setEndpoint).catch(setError);
  }, [id]);

  if (error) return <ErrorBanner error={error} />;
  if (!endpoint) return <div className="muted">Loading…</div>;

  return (
    <div className="narrow">
      <h1>Edit {endpoint.name}</h1>
      <EndpointForm
        initial={{
          name: endpoint.name,
          url: endpoint.url,
          httpMethod: endpoint.httpMethod,
          intervalSeconds: endpoint.intervalSeconds,
          timeoutMs: endpoint.timeoutMs,
          expectedStatus: endpoint.expectedStatus,
          followRedirects: endpoint.followRedirects,
          active: endpoint.active,
        }}
        submitLabel="Save changes"
        onCancel={() => router.back()}
        onSubmit={async (body) => {
          await api.updateEndpoint(id, body);
          router.replace(`/endpoints/${id}`);
        }}
      />
    </div>
  );
}
