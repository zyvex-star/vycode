// Cloudflare Worker: meneruskan laporan aplikasi ke GitHub Issues.
// Secret GITHUB_TOKEN: token fine-grained, hanya repo vycode, izin Issues: Read and write.
export default {
  async fetch(request, env) {
    if (request.method !== "POST") return new Response("Method not allowed", { status: 405 });
    const raw = await request.text();
    if (raw.length > 6000) return new Response("Terlalu besar", { status: 413 });
    let data;
    try { data = JSON.parse(raw); } catch { return new Response("JSON tidak valid", { status: 400 }); }
    const title = String(data.title || "").trim().slice(0, 100);
    const body = String(data.body || "").trim().slice(0, 3500).replaceAll("@", "@\u200b");
    if (!title || !body) return new Response("Kosong", { status: 400 });
    const res = await fetch("https://api.github.com/repos/zyvex-star/vycode/issues", {
      method: "POST",
      headers: { Authorization: `Bearer ${env.GITHUB_TOKEN}`, Accept: "application/vnd.github+json", "User-Agent": "vycode-lapor" },
      body: JSON.stringify({ title: `[Laporan] ${title}`, body }),
    });
    return new Response(res.ok ? "ok" : "gagal", { status: res.ok ? 201 : 502 });
  },
};
