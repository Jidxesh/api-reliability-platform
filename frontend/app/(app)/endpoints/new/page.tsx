"use client";

import { useRouter } from "next/navigation";
import { DEFAULT_ENDPOINT, EndpointForm } from "@/components/EndpointForm";
import { api } from "@/lib/api";

export default function NewEndpointPage() {
  const router = useRouter();
  return (
    <div className="narrow">
      <h1>Add endpoint</h1>
      <EndpointForm
        initial={DEFAULT_ENDPOINT}
        submitLabel="Start monitoring"
        onCancel={() => router.back()}
        onSubmit={async (body) => {
          const created = await api.createEndpoint(body);
          router.replace(`/endpoints/${created.id}`);
        }}
      />
    </div>
  );
}
