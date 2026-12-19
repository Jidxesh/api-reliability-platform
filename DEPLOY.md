# Deploying on free tiers

| Piece | Host | Free-tier notes |
|---|---|---|
| Frontend (Next.js) | Vercel | Always on |
| Backend (all roles in one instance) | Render web service | 512 MB; sleeps after 15 idle min, kept awake by `.github/workflows/keep-awake.yml` |
| Redis | Render Key Value | Created by `render.yaml` |
| Postgres | Neon | 0.5 GB storage |
| Kafka | Aiven | Limited topics and partitions; the `cloud` profile caps partitions at 2 |

## 1. Postgres on Neon

1. Create a project at https://neon.tech (any region near Render's, e.g. US East or Frankfurt).
2. From **Connect**, take the host, database, user and password, and build:
   - `DB_URL` = `jdbc:postgresql://<host>/<database>?sslmode=require`
   - `DB_USER`, `DB_PASSWORD`

Flyway creates the schema on first start.

## 2. Kafka on Aiven

1. Create a **free** Apache Kafka service at https://console.aiven.io.
2. On the service's **Overview** page, note the **Service URI** (`host:port`) and download
   **Access Key** (`service.key`), **Access Certificate** (`service.cert`) and **CA Certificate** (`ca.pem`).
3. Values for Render:
   - `KAFKA_BOOTSTRAP` = the Service URI
   - `KAFKA_ACCESS_KEY` = full contents of `service.key`
   - `KAFKA_ACCESS_CERT` = full contents of `service.cert`
   - `KAFKA_CA_CERT` = full contents of `ca.pem`
4. The backend tries to create its topics on start. If the logs show topic-creation errors, create
   these four in the Aiven console (2 partitions each) and redeploy:
   `arp.check-results`, `arp.check-results.DLT`, `arp.incident-events`, `arp.incident-events.DLT`.
   If replication errors mention the replica count, set `ARP_KAFKA_REPLICAS` to what the plan allows.

## 3. Backend on Render

1. At https://dashboard.render.com choose **New > Blueprint** and pick this GitHub repo.
   Render reads `render.yaml` and creates `arp-backend` and `arp-redis`.
2. Paste the values from steps 1 and 2 when prompted. Leave `ARP_CORS_ORIGINS` as
   `https://placeholder.invalid` for now; it is set in step 5.
3. When the deploy is live, open `https://<your-service>.onrender.com/actuator/health/liveness`
   and expect `{"status":"UP"}`.

## 4. Frontend on Vercel

1. At https://vercel.com/new import this repo and set **Root Directory** to `frontend`.
2. Add the environment variable `NEXT_PUBLIC_API_BASE_URL` = your Render URL (no trailing slash).
3. Deploy and note the site URL.

## 5. Connect them

1. In Render, set `ARP_CORS_ORIGINS` to the Vercel URL (comma-separate several) and save; Render redeploys.
2. In GitHub, **Settings > Secrets and variables > Actions > Variables**, add `BACKEND_URL` = the Render URL.
   The keep-awake workflow then pings the backend every 10 minutes.
