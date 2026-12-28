# WORLD VPN · Render

World VPN provisions each paid subscription on both H1Cloud locations: Spain (ES) and Germany (DE). It exposes one combined VLESS subscription URL containing the active links from both locations.

## Required environment variables

- `DATABASE_URL` — dedicated Render PostgreSQL URL (do not reuse WORLD TG SHOP databases).
- `TELEGRAM_BOT_TOKEN` — token for `@World_VPN_Administrator_bot`.
- `TELEGRAM_WEBHOOK_SECRET` — random secret used by Telegram webhook header.
- `ADMIN_TELEGRAM_IDS` — comma-separated admin Telegram IDs.
- `H1_ES_API_URL`, `H1_ES_API_TOKEN` — Spain H1Cloud API base URL (with or without `/api`) and token.
- `H1_DE_API_URL`, `H1_DE_API_TOKEN` — Germany H1Cloud API base URL (with or without `/api`) and token.
- `PUBLIC_BASE_URL` — optional public base URL for the combined subscription feed; defaults to the Render service URL.
- `VPN_DEVICE_LIMIT`, `VPN_TRAFFIC_LIMIT_GB` — paid-user limits.
- `WORLD_SHOP_WEBHOOK_SECRET` — existing shop integration signing secret, if this service is to receive shop orders.

Secrets must be entered as Render environment secrets, never committed to Git.

## Endpoints

- `GET /health`
- `GET /api/regions`
- `GET /sub/:id` — combined base64 VLESS feed for the user's active Spain + Germany links.
- `POST /telegram/webhook`
- `POST /api/shop/activate`

Admin commands: `/start`, `/status`, `/inbounds es|de`, `/testkey es|de`.

The signed shop webhook keeps the existing paid-order fields (`order_id`, `telegram_id`, `term_code`, `amount_rub`, `payment_status`). A successful paid order provisions both ES and DE and returns one combined subscription URL.

## Important API compatibility note

The H1Cloud adapter uses the documented node API under `/api`: `GET /clients/{name}`, `POST /create` with `days`, and `PATCH /edit` with `name` + `days`. It reads VLESS entries from `client.links` / `client.link`. Paid orders create or renew the same client name on both locations. The public `/sub/:id` endpoint combines both regions' VLESS entries into one base64 subscription feed. Do not switch off the existing Cloudflare Worker until Render and one real test client in each region are verified.
