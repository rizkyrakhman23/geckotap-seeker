// GeckoTap — optional Cloudflare Worker proxy for CoinGecko Analyst/Pro API.
// Deploy with `wrangler deploy`. The Android app works WITHOUT this proxy
// (public CoinGecko / GeckoTerminal endpoints, no key). Use it only if you
// want server-side rate limits / an Analyst key that never ships in the APK.
//
//   1. wrangler secret put CG_PRO_API_KEY
//   2. In the app: Settings -> Custom proxy base URL -> https://<your-worker>.workers.dev
//   3. The app then calls <worker>/simple/price?... and the worker adds
//      the x-cg-pro-api-key header server-side.
//
// No key is ever stored in the app, in git, or in the APK.
export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (!url.pathname.startsWith("/simple/price")) {
      return new Response("Not found", { status: 404 });
    }
    const base = env.CG_PRO_API_KEY
      ? "https://pro-api.coingecko.com/api/v3"
      : "https://api.coingecko.com/api/v3";
    const target = `${base}/simple/price${url.search}`;
    const headers = { Accept: "application/json" };
    if (env.CG_PRO_API_KEY) {
      headers["x-cg-pro-api-key"] = env.CG_PRO_API_KEY;
    }
    const res = await fetch(target, { headers });
    const body = await res.text();
    return new Response(body, {
      status: res.status,
      headers: {
        "content-type": "application/json",
        "access-control-allow-origin": "*",
        "cache-control": "public, max-age=30",
      },
    });
  },
};
