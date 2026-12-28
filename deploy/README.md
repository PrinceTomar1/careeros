# Deploying the CareerOS API on an always-on VM

The API runs on an **Oracle Cloud "Always Free" Ampere VM** alongside CodePilot. The two share one
Caddy reverse proxy for automatic HTTPS. It has no cold starts and no instance-hour budget. The
React frontend stays a free static site on Render and calls the API cross-origin.

```
browser ─▶ careeros-frontend (Render static site)
   │ HTTPS, JWT
   ▼
Caddy (shared, from codepilot/deploy/edge) ─▶ backend (Spring Boot) ─▶ Postgres 18 + pgvector
                                                    └──────────────▶ Redis (cache)
```

## First-time setup

**1. Prepare the host.** Follow steps 1–3 of
[CodePilot's deploy guide](https://github.com/PrinceTomar1/codepilot/blob/master/deploy/README.md).
That covers creating the VM, getting a hostname and running `server-setup.sh`, which installs
Docker, the firewall rules, backups and auto-deploy. Add a second hostname for this API, e.g.
`careeros-api-yourname.duckdns.org`.

**2. Configure and start:**
```bash
git clone https://github.com/PrinceTomar1/careeros.git /opt/apps/careeros
cd /opt/apps/careeros/deploy
cp .env.example .env && nano .env
docker compose -f docker-compose.prod.yml up -d --build
```

**3. Expose it.** Set `CAREEROS_API_DOMAIN` in `/opt/apps/codepilot/deploy/edge/.env`, then run
`docker compose up -d` in that directory. Check it:
```bash
curl -s https://<CAREEROS_API_DOMAIN>/actuator/health    # {"status":"UP"}
```

**4. Point the frontend at it.** In the Render static site's environment, set
`VITE_API_BASE_URL=https://<CAREEROS_API_DOMAIN>/api` and redeploy. Vite inlines it at build
time. The static site must also keep its `/* → /index.html` rewrite rule.

## Moving existing data from another Postgres (e.g. Neon)

Run this before step 2's `up`. Stop the old backend first so nothing writes in between.
```bash
cd /opt/apps/careeros/deploy
docker compose -f docker-compose.prod.yml up -d postgres
docker run --rm pgvector/pgvector:pg18 \
  pg_dump "postgresql://USER:PASSWORD@HOST/DB?sslmode=require" \
  --format=custom --no-owner --no-acl > /tmp/careeros.dump
docker compose -f docker-compose.prod.yml exec -T postgres \
  pg_restore -U careeros -d careeros --no-owner --no-acl --exit-on-error < /tmp/careeros.dump
rm /tmp/careeros.dump
docker compose -f docker-compose.prod.yml up -d --build
```
Flyway sees the restored schema history and doesn't re-run migrations.

## Operating it

| Task | How |
|---|---|
| Deploy a change | Push to `master`. The host's `auto-deploy` timer pulls and rebuilds within 5 minutes (`journalctl -u auto-deploy`) |
| Logs | `docker compose -f docker-compose.prod.yml logs -f backend` |
| Backups | Daily at 02:30 to `/opt/backups/careeros-<date>.dump`, kept 14 days. Restore with `pg_restore` as above |
