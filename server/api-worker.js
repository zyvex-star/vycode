// Cloudflare Worker "vycode-api". Secrets: DATABASE_URL, AUTH_URL, OWNER_EMAIL, ADMIN_PASSWORD
const json = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json", "Cache-Control": "no-store" } });
const fail = (error, status = 400) => json({ error }, status);

async function sql(env, query, params = []) {
  const host = new URL(env.DATABASE_URL).hostname.replace(/^[^.]+\./, "api.");
  const res = await fetch(`https://${host}/sql`, {
    method: "POST",
    headers: { "Neon-Connection-String": env.DATABASE_URL, "Content-Type": "application/json" },
    body: JSON.stringify({ query, params }),
  });
  if (!res.ok) throw new Error(await res.text());
  return (await res.json()).rows;
}

const hash = async (s) => new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s)));

// Sesi diperiksa ke Neon Auth, bukan dipercaya dari aplikasi
async function user(request, env) {
  const cookie = request.headers.get("X-Session");
  if (!cookie) return null;
  const res = await fetch(`${env.AUTH_URL}/get-session`, { headers: { Cookie: cookie, Origin: new URL(request.url).origin } });
  const u = res.ok ? (await res.json().catch(() => null))?.user : null;
  if (!u || !u.emailVerified) return null;
  const owner = u.email.toLowerCase() === String(env.OWNER_EMAIL).toLowerCase();
  let name = String(u.name || "Pengguna").trim().slice(0, 24) || "Pengguna";
  if (!owner && /zyvex|admin|vycode|moderator/i.test(name.normalize("NFKD"))) name = "Pengguna";
  const [p] = await sql(env, `insert into profiles (id, name, verified) values ($1, $2, $3)
    on conflict (id) do update set verified = profiles.verified or excluded.verified returning *`, [u.id, name, owner]);
  return { ...p, owner, email: u.email };
}

async function admin(request, env, path) {
  // Pemilik yang sudah login di aplikasi tidak perlu password
  const me = await user(request, env);
  if (!me?.owner) {
  const ip = request.headers.get("CF-Connecting-IP") || "?";
  const [{ n }] = await sql(env, "select count(*)::int as n from admin_fails where ip = $1 and at > now() - interval '15 minutes'", [ip]);
  if (n >= 8) return fail("Terlalu banyak percobaan, tunggu 15 menit", 429);
  const given = await hash(request.headers.get("Authorization") || "");
  const real = await hash(`Bearer ${env.ADMIN_PASSWORD}`);
  if (!env.ADMIN_PASSWORD || !given.every((b, i) => b === real[i])) {
    await sql(env, "insert into admin_fails (ip) values ($1)", [ip]);
    return fail("Password salah", 401);
  }
  }
  if (path === "/admin/data") return json({
    users: await sql(env, "select id, name, verified, banned from profiles order by created_at desc limit 200"),
    messages: await sql(env, `select m.id, m.body, p.name, p.id as user_id, (select count(*)::int from reports r where r.message_id = m.id) as reports
      from messages m join profiles p on p.id = m.user_id order by reports desc, m.id desc limit 100`),
    announcements: await sql(env, "select id, title, body from announcements order by id desc limit 50"),
  });
  const d = await request.json().catch(() => ({}));
  if (path === "/admin/announce") await sql(env, "insert into announcements (title, body) values ($1, $2)", [String(d.title).slice(0, 80), String(d.body).slice(0, 1000)]);
  else if (path === "/admin/announce/delete") await sql(env, "delete from announcements where id = $1", [d.id]);
  else if (path === "/admin/message/delete") await sql(env, "delete from messages where id = $1", [d.id]);
  else if (path === "/admin/ban") await sql(env, "update profiles set banned = not banned where id = $1", [d.id]);
  else return fail("Tidak ada", 404);
  return json({ ok: true });
}

const page = `<!DOCTYPE html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Admin Vycode</title>
<style>body{background:#000;color:#fff;font:15px system-ui;max-width:640px;margin:auto;padding:16px}input,textarea,button{font:inherit;border-radius:12px;border:0;padding:10px;margin:4px 0}
input,textarea{width:100%;box-sizing:border-box;background:#1c1c1e;color:#fff}button{background:#ff7a00;font-weight:700}div.c{background:#1c1c1e;border-radius:14px;padding:12px;margin:8px 0;overflow-wrap:anywhere}</style>
<h1>Admin Vycode</h1><input id="pw" type="password" placeholder="Password admin"><button id="in">Masuk</button>
<h2>Pengumuman baru</h2><input id="t" placeholder="Judul"><textarea id="b" rows="3" placeholder="Isi"></textarea><button id="add">Kirim</button><div id="list"></div>
<script>
const $ = (i) => document.getElementById(i);
async function call(path, body) {
  const r = await fetch(path, { method: body ? "POST" : "GET", headers: { Authorization: "Bearer " + $("pw").value }, body: body && JSON.stringify(body) });
  const d = await r.json(); if (!r.ok) { alert(d.error); throw d; } return d;
}
function card(title, text, actions) {
  const c = document.createElement("div"); c.className = "c";
  const h = document.createElement("b"), p = document.createElement("p"); h.textContent = title; p.textContent = text; c.append(h, p);
  for (const [label, path, id] of actions) {
    const x = document.createElement("button"); x.textContent = label;
    x.onclick = async () => { if (confirm(label + "?")) { await call(path, { id }); load(); } }; c.append(x, " ");
  }
  $("list").append(c);
}
function head(t) { const h = document.createElement("h2"); h.textContent = t; $("list").append(h); }
async function load() {
  const d = await call("/admin/data"); $("list").textContent = "";
  head("Pengumuman"); d.announcements.forEach((a) => card(a.title, a.body, [["Hapus", "/admin/announce/delete", a.id]]));
  head("Pesan"); d.messages.forEach((m) => card(m.name + (m.reports ? " · dilaporkan " + m.reports + "x" : ""), m.body, [["Hapus", "/admin/message/delete", m.id], ["Ban/Unban", "/admin/ban", m.user_id]]));
  head("Pengguna (" + d.users.length + ")"); d.users.forEach((u) => card(u.name + (u.verified ? " ✔" : ""), u.banned ? "DIBAN" : "aktif", [["Ban/Unban", "/admin/ban", u.id]]));
}
$("in").onclick = load;
$("add").onclick = async () => { await call("/admin/announce", { title: $("t").value, body: $("b").value }); $("t").value = $("b").value = ""; load(); };
</script>`;

export default {
  async fetch(request, env) {
    const { pathname: path, searchParams } = new URL(request.url);
    const post = request.method === "POST";
    try {
      if (path === "/admin") return new Response(page, { headers: { "Content-Type": "text/html;charset=utf-8", "X-Frame-Options": "DENY" } });
      if (path.startsWith("/admin/")) return await admin(request, env, path);
      if (path === "/") return new Response("Vycode: email terverifikasi. Kembali ke aplikasi lalu ketuk Masuk.", { headers: { "Content-Type": "text/plain;charset=utf-8" } });
      if (path === "/config") return json({ auth: env.AUTH_URL });
      if (path === "/announcements") return json(await sql(env, "select id, title, body from announcements order by id desc limit 30"));
      if (path === "/chat" && !post) return json(await sql(env, `select m.id, m.body, m.user_id, p.name, p.verified from messages m
        join profiles p on p.id = m.user_id where not p.banned and m.id > $1 order by m.id desc limit 100`, [Number(searchParams.get("after")) || 0]));
      if (!post) return fail("Tidak ada", 404);
      const me = await user(request, env);
      if (!me) return fail("Masuk dulu dan verifikasi email", 401);
      if (me.banned) return fail("Akun diblokir", 403);
      if (Number(request.headers.get("Content-Length")) > 4000) return fail("Terlalu besar", 413);
      const d = await request.json().catch(() => ({}));
      if (path === "/chat") {
        const body = String(d.text || "").trim().slice(0, 500);
        if (!body) return fail("Pesan kosong");
        const rows = await sql(env, `insert into messages (user_id, body) select $1, $2
          where not exists (select 1 from messages where user_id = $1 and created_at > now() - interval '5 seconds') returning id`, [me.id, body]);
        return rows.length ? json({ ok: true }) : fail("Tunggu 5 detik", 429);
      }
      if (path === "/me") {
        const [{ n }] = await sql(env, "select count(*)::int as n from messages where user_id = $1", [me.id]);
        return json({ name: me.name, email: me.email, verified: me.verified, owner: me.owner, messages: n });
      }
      if (path === "/profile") {
        const name = String(d.name || "").trim().slice(0, 24);
        if (name.length < 2) return fail("Nama minimal 2 huruf");
        if (!me.owner && /zyvex|admin|vycode|moderator/i.test(name.normalize("NFKD"))) return fail("Nama itu tidak boleh dipakai");
        await sql(env, "update profiles set name = $2 where id = $1", [me.id, name]);
        return json({ ok: true });
      }
      if (path === "/chat/report") {
        await sql(env, "insert into reports (message_id, user_id) values ($1, $2) on conflict do nothing", [Number(d.id), me.id]);
        return json({ ok: true });
      }
      if (path === "/account/delete") {
        await sql(env, "delete from profiles where id = $1", [me.id]);
        await sql(env, 'delete from neon_auth."user" where id::text = $1', [me.id]);
        return json({ ok: true });
      }
      return fail("Tidak ada", 404);
    } catch (e) {
      console.error(e);
      return fail("Server bermasalah", 500);
    }
  },
};
