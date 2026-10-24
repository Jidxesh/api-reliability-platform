export default function AuthLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="auth-screen">
      <div className="auth-brand">
        <span className="brand-mark" aria-hidden>
          ◉
        </span>
        API Reliability
      </div>
      {children}
    </div>
  );
}
