import { ApiError } from "@/lib/api";

export function ErrorBanner({ error }: { error: Error | null }) {
  if (!error) return null;
  return (
    <div className="alert" role="alert">
      {error.message}
      {error instanceof ApiError && error.problem.errors && (
        <ul>
          {Object.entries(error.problem.errors).map(([field, msg]) => (
            <li key={field}>
              <strong>{field}</strong>: {msg}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
