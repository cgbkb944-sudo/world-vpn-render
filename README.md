# WORLD VPN · Render

Dual-region API for Spain (ES) and Germany (DE). The service keeps the two H1Cloud panels independent and routes a paid order to the region supplied in its signed webhook payload.

## Required environment variables

- `DATABASE_URL` — dedicated Render PostgreSQL URL (do not reuse WORLD TG SHOP databases).
- `TELEGRAM_BOT_TOKEN` — token for `@World_VPN_Administrator_bot`.
- `TELEGRAM_WEBHOOK_SECRET` — random secret used by Telegram webhook header.
- `ADMIN_TELEGRAM_IDS` — comma-separated admin Telegram IDs.
- `H1_ES_API_URL`, `H1_ES_API_TOKEN` — Spain H1Cloud API URL and token.
- `H1_DE_API_URL`, `H1_DE_API_TOKEN` — Germany H1Cloud API URL and token.
- `VPN_DEVICE_LIMIT`, `VPN_TRAFFIC_LIMIT_GB` — paid-user limits.
- `WORLD_SHOP_WEBHOOK_SECRET` — existing shop integration signing secret, if this service is to receive shop orders.

Secrets must be entered as Render environment secrets, never committed to Git.

## Endpoints

- `GET /health`
- `GET /api/regions`
- `POST /telegram/webhook`
- `POST /api/shop/activate`

Admin commands: `/start`, `/status`, `/inbounds es|de`, `/testkey es|de`.

The shop webhook must include `region` (or `country` / `server`) with value `es` or `de`, as well as the existing signed paid-order fields.

## Important API compatibility note

This first Render adapter follows the H1Cloud API paths and response fields already used by the existing Cloudflare Worker (`/inbounds`, `/clients/{name}`, `/create`). Before production sales, verify the H1Cloud API contract and run one create/read/delete or test-client lifecycle per region. Do not switch off the existing Cloudflare Worker until Render is deployed and verified.
