"use client";

import { useEffect, useState } from "react";
import { api } from "@/lib/api";
import { ErrorBanner } from "./ErrorBanner";

export function SettingsForm() {
  const [webhookUrl, setWebhookUrl] = useState("");
  const [saved, setSaved] = useState<string | null>(null);
  const [loaded, setLoaded] = useState(false);
  const [error, setError] = useState<Error | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState<"save" | "test" | null>(null);

  useEffect(() => {
    api
      .settings()
      .then((s) => {
        setWebhookUrl(s.webhookUrl ?? "");
        setSaved(s.webhookUrl);
        setLoaded(true);
      })
      .catch(setError);
  }, []);

  async function run(kind: "save" | "test", action: () => Promise<string>) {
    setBusy(kind);
    setError(null);
    setNotice(null);
    try {
      setNotice(await action());
    } catch (err) {
      setError(err as Error);
    } finally {
      setBusy(null);
    }
  }

  const save = (e: React.FormEvent) => {
    e.preventDefault();
    void run("save", async () => {
      const res = await api.updateSettings({ webhookUrl: webhookUrl.trim() || null });
      setWebhookUrl(res.webhookUrl ?? "");
      setSaved(res.webhookUrl);
      return res.webhookUrl ? "Webhook saved." : "Webhook removed.";
    });
  };

  const test = () =>
    run("test", async () => {
      await api.testWebhook();
      return "Test message sent. Check your channel.";
    });

  const dirty = (webhookUrl.trim() || null) !== saved;

  return (
    <div className="narrow">
      <h1>Settings</h1>
      <form className="card form" onSubmit={save}>
        <div>
          <h2>Incident webhook</h2>
          <p className="muted small">
            Get a message whenever an incident opens or resolves, in addition to email. Paste a Slack or Discord
            incoming-webhook URL, or any HTTPS endpoint that accepts JSON.
          </p>
        </div>
        <ErrorBanner error={error} />
        {notice && <div className="notice">{notice}</div>}
        <label className="field">
          <span>Webhook URL</span>
          <input
            type="url"
            maxLength={2048}
            value={webhookUrl}
            disabled={!loaded}
            onChange={(e) => setWebhookUrl(e.target.value)}
            placeholder="https://hooks.slack.com/services/…"
          />
          <small className="muted">
            Slack: <code>hooks.slack.com/services/…</code> · Discord: <code>discord.com/api/webhooks/…</code> · Other
            URLs receive a JSON body with <code>event</code>, <code>endpoint</code>, <code>url</code>,{" "}
            <code>reason</code> and <code>text</code>.
          </small>
        </label>
        <div className="actions">
          <button type="button" className="btn btn-ghost" onClick={test} disabled={!saved || dirty || busy !== null}>
            {busy === "test" ? "Sending…" : "Send test"}
          </button>
          <button type="submit" className="btn btn-primary" disabled={!loaded || !dirty || busy !== null}>
            {busy === "save" ? "Saving…" : "Save"}
          </button>
        </div>
      </form>
    </div>
  );
}
