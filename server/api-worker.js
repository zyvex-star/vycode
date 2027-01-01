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

// Saringan kata kasar
const rude = /\b(anjing|anjg|bangsat|bajingan|kontol|memek|ngentot|goblok|tolol|jancok|asu|fuck|bitch|idiot)\b/;
const toxic = (t) => rude.test(t.toLowerCase().replace(/[013457]/g, (c) => ({ 0: "o", 1: "i", 3: "e", 4: "a", 5: "s", 7: "t" })[c]).replace(/(.)\1+/g, "$1"));
const MANUAL = ["Moderator", "Kontributor", "Penguji", "Donatur", "Perayaan"];

// Klub yang tampil di samping nama: pilihan pengguna, atau otomatis (klub miliknya dulu). 0 = sembunyikan
// Angka pertama menandai klub terverifikasi (klub bertanda, atau milik pemilik aplikasi)
const clubOf = (p, env) => `(select (case when 'Terverifikasi' = any(k.badges) or exists(select 1 from neon_auth."user" o where o.id::text = k.owner
  and lower(o.email) = lower('${String(env.OWNER_EMAIL).replace(/'/g, "''")}')) then '1' else '0' end) || k.name
  from members m join clubs k on k.id = m.club_id where m.user_id = ${p}.id and not k.banned and ${p}.club_tag is distinct from 0
  order by (k.id = ${p}.club_tag) desc nulls last, (k.owner = ${p}.id) desc, k.id limit 1) as club`;
const withClub = (x) => ({ ...x, club: tag(x.club?.slice(1)), club_verified: x.club?.[0] === "1" });
// Singkatan: huruf awal tiap kata, atau 4 huruf pertama
const tag = (name) => {
  if (!name) return "";
  const words = name.split(/[^\p{L}\p{N}]+/u).filter(Boolean);
  return (words.length > 1 ? words.map((x) => [...x][0]).join("") : [...(words[0] || "")].join("")).slice(0, 4).toUpperCase();
};

// Badge khusus pemilik aplikasi, dicocokkan dengan email di server
const isOwner = (p, env) => `exists(select 1 from neon_auth."user" u where u.id::text = ${p}.id and lower(u.email) = lower('${String(env.OWNER_EMAIL).replace(/'/g, "''")}')) as limited`;

async function profile(env, id) {
  const [p] = await sql(env, `select id, name, bio, status, link, links, title, club_tag, avatar_v, verified, ${clubOf("profiles", env)}, ${isOwner("profiles", env)}, array_to_json(badges) as badges, created_at < now() - interval '30 days' as old,
    (select count(*)::int from messages where user_id = $1) as messages,
    (select count(*)::int from follows where target = $1) as followers,
    (select count(*)::int from follows where follower = $1) as following from profiles where id = $1 and not banned`, [id]);
  if (!p) return null;
  const badges = [...(p.limited ? ["Limited Edition"] : []), ...(p.verified ? ["Terverifikasi"] : []), ...(p.badges || []), p.old ? "Anggota Lama" : "Pendatang Baru"];
  if (p.messages >= 50) badges.push("Aktif Ngobrol");
  if (p.messages >= 500) badges.push("Legenda");
  if (p.followers >= 10) badges.push("Populer");
  return { ...withClub(p), badges, links: (p.links || "").split("\n").filter(Boolean) };
}

// Notifikasi instan lewat Firebase Cloud Messaging
let googleToken = { value: "", until: 0 };
const b64url = (data) => btoa(String.fromCharCode(...new Uint8Array(data))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const text64 = (o) => b64url(new TextEncoder().encode(JSON.stringify(o)));

async function accessToken(account) {
  const now = Math.floor(Date.now() / 1000);
  if (googleToken.until > now + 60) return googleToken.value;
  const pem = account.private_key.replace(/-----[^-]+-----|\s/g, "");
  const key = await crypto.subtle.importKey("pkcs8", Uint8Array.from(atob(pem), (c) => c.charCodeAt(0)), { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const input = `${text64({ alg: "RS256", typ: "JWT" })}.${text64({ iss: account.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging", aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600 })}`;
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(input));
  const res = await fetch("https://oauth2.googleapis.com/token", { method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${input}.${b64url(signature)}` }) });
  if (!res.ok) throw new Error(await res.text());
  const data = await res.json();
  googleToken = { value: data.access_token, until: now + data.expires_in };
  return googleToken.value;
}

// Kegagalan notifikasi tidak boleh menggagalkan aksi utamanya
async function push(env, target, data) {
  if (!env.FIREBASE_SERVICE_ACCOUNT) return;
  try {
    const account = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);
    const res = await fetch(`https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`, {
      method: "POST",
      headers: { Authorization: `Bearer ${await accessToken(account)}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: { ...target, data, android: { priority: "HIGH" } } }),
    });
    if (res.status === 404 && target.token) await sql(env, "delete from tokens where token = $1", [target.token]);
    else if (!res.ok) console.error(await res.text());
  } catch (e) {
    console.error(e);
  }
}

async function pushUser(env, id, data) {
  const rows = await sql(env, "select token from tokens where user_id = $1 order by at desc limit 3", [id]).catch(() => []);
  for (const r of rows) await push(env, { token: r.token }, data);
}

async function warn(env, id, text) {
  await pushUser(env, id, { type: "warning", title: "⚠️ Peringatan", body: text });
  await sql(env, "insert into notices (user_id, body) values ($1, $2)", [id, text]);
}

// Poin: 1 per pesan, 10 per anggota. Level n butuh 50 x (n-1)^2 poin
const levelOf = (points) => Math.floor(Math.sqrt(points / 50)) + 1;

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
  // Bandingkan semua byte agar waktu respons tidak membocorkan kecocokan
  if (!env.ADMIN_PASSWORD || given.reduce((diff, b, i) => diff | (b ^ real[i]), 0) !== 0) {
    await sql(env, "insert into admin_fails (ip) values ($1)", [ip]);
    return fail("Password salah", 401);
  }
  }
  if (path === "/admin/data") return json({
    users: await sql(env, "select id, name, verified, banned, array_to_json(badges) as badges, warnings from profiles order by created_at desc limit 200"),
    messages: await sql(env, `select m.id, m.body, p.name, p.id as user_id, k.name as club, (select count(*)::int from reports r where r.message_id = m.id) as reports
      from messages m join profiles p on p.id = m.user_id left join clubs k on k.id = m.club_id order by reports desc, m.id desc limit 100`),
    announcements: await sql(env, "select id, title, body, type, popup from announcements order by id desc limit 50"),
    rewards: await sql(env, "select id, badge, level from rewards order by level, id"),
    clubs: (await sql(env, `select c.id, c.name, array_to_json(c.badges) as badges, c.banned, c.level_override,
      (select count(*)::int from members m where m.club_id = c.id) as members,
      (select count(*)::int from messages x where x.club_id = c.id) as chats from clubs c order by c.id desc limit 100`))
      .map((c) => ({ ...c, level: c.level_override || levelOf(c.chats + c.members * 10) })),
    tickets: await sql(env, `select t.id, t.body, p.name, t.target_id, q.name as target from tickets t join profiles p on p.id = t.user_id
      left join profiles q on q.id = t.target_id where not t.done order by t.id desc limit 100`),
  });
  const d = await request.json().catch(() => ({}));
  if (path === "/admin/announce") {
    const title = String(d.title).slice(0, 80), body = String(d.body).slice(0, 1000);
    const type = ["info", "success", "warning", "danger"].includes(d.type) ? d.type : "info";
    const link = String(d.link || "").startsWith("https://") ? String(d.link).slice(0, 200) : "";
    const [a] = await sql(env, "insert into announcements (title, body, type, popup, link) values ($1, $2, $3, $4::boolean, $5) returning id", [title, body, type, !!d.popup, link]);
    await push(env, { topic: "all" }, { type: "news", ntype: type, id: String(a.id), title, body });
  }
  else if (path === "/admin/announce/delete") await sql(env, "delete from announcements where id = $1", [d.id]);
  else if (path === "/admin/message/delete") await sql(env, "delete from messages where id = $1", [d.id]);
  else if (path === "/admin/ban") await sql(env, "update profiles set banned = not banned where id = $1", [d.id]);
  else if (path === "/admin/avatar/remove") await sql(env, "update profiles set avatar = null, avatar_v = 0 where id = $1", [d.id]);
  else if (path === "/admin/verify") await sql(env, "update profiles set verified = not verified where id = $1", [d.id]);
  else if (path === "/admin/reward") {
    const badge = String(d.badge || "").trim().slice(0, 30), level = Math.floor(Number(d.level));
    if (!badge || !(level >= 1 && level <= 100)) return fail("Isi nama badge dan level 1-100");
    await sql(env, "insert into rewards (badge, level) values ($1, $2) on conflict (badge) do update set level = excluded.level", [badge, level]);
  } else if (path === "/admin/reward/delete") await sql(env, "delete from rewards where id = $1", [d.id]);
  else if (path === "/admin/club/badge") {
    const badge = String(d.badge || "").trim().slice(0, 30);
    if (!badge) return fail("Nama badge kosong");
    await sql(env, "update clubs set badges = case when $2 = any(badges) then array_remove(badges, $2) else array_append(badges, $2) end where id = $1", [d.id, badge]);
  }
  else if (path === "/admin/club/ban") await sql(env, "update clubs set banned = not banned where id = $1", [d.id]);
  else if (path === "/admin/club/level") {
    const level = Math.floor(Number(d.level)) || 0;
    if (level < 0 || level > 100) return fail("Level 1-100");
    await sql(env, "update clubs set level_override = nullif($2::int, 0) where id = $1", [d.id, level]);
  }
  else if (path === "/admin/event") {
    const event = ["natal", "tahunbaru", "ramadan", "idulfitri", "merdeka", "imlek", "ultah"].includes(d.event) ? d.event : "";
    await sql(env, "insert into settings (key, value) values ('event', $1) on conflict (key) do update set value = excluded.value", [event]);
  }
  else if (path === "/admin/ticket/done") await sql(env, "update tickets set done = true where id = $1", [d.id]);
  else if (path === "/admin/warn") {
    await sql(env, "update profiles set warnings = warnings + 1 where id = $1", [d.id]);
    await warn(env, d.id, "Peringatan dari admin: jaga kesopanan di Diskusi. Pelanggaran berulang bisa berujung blokir.");
  } else if (path === "/admin/badge" && MANUAL.includes(d.badge)) {
    await sql(env, "update profiles set badges = case when $2 = any(badges) then array_remove(badges, $2) else array_append(badges, $2) end where id = $1", [d.id, d.badge]);
  } else return fail("Tidak ada", 404);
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

// Kembalikan true bila sudah melewati batas
async function limited(env, key, max, minutes) {
  await sql(env, "delete from hits where at < now() - interval '1 day'");
  await sql(env, "insert into hits (key) values ($1)", [key]);
  const [{ n }] = await sql(env, "select count(*)::int as n from hits where key = $1 and at > now() - make_interval(mins => $2::int)", [key, minutes]);
  return n > max;
}

const actions = {
  "sign-up": ["/sign-up/email", 5, 60], "sign-in": ["/sign-in/email", 8, 15], "verify": ["/email-otp/verify-email", 8, 15],
  "resend": ["/email-otp/send-verification-otp", 3, 15], "forgot": ["/email-otp/send-verification-otp", 3, 15], "reset": ["/email-otp/reset-password", 6, 15],
};

async function auth(request, env, name) {
  const action = actions[name];
  if (!action) return fail("Tidak ada", 404);
  const [path, max, minutes] = action;
  const d = await request.json().catch(() => ({}));
  const email = String(d.email || "").trim().toLowerCase().slice(0, 120);
  if (!email.includes("@")) return fail("Email tidak valid");
  const ip = request.headers.get("CF-Connecting-IP") || "?";
  if (await limited(env, `${name}:ip:${ip}`, max * 3, minutes) || await limited(env, `${name}:${email}`, max, minutes))
    return fail(`Terlalu banyak percobaan. Coba lagi ${minutes} menit lagi.`, 429);
  const origin = new URL(request.url).origin;
  const password = String(d.password || "").slice(0, 128), otp = String(d.otp || "").slice(0, 8);
  const body = {
    "sign-up": { email, password, name: String(d.name || "Pengguna").slice(0, 24), callbackURL: origin },
    "sign-in": { email, password }, "verify": { email, otp },
    "resend": { email, type: "email-verification" }, "forgot": { email, type: "forget-password" },
    "reset": { email, otp, password },
  }[name];
  const res = await fetch(env.AUTH_URL + path, { method: "POST", headers: { "Content-Type": "application/json", Origin: origin }, body: JSON.stringify(body) });
  if (!res.ok) {
    const e = await res.json().catch(() => ({}));
    return fail(e.message || "Gagal", res.status);
  }
  return json({ session: (res.headers.getSetCookie?.() || []).map((c) => c.split(";")[0]).join("; ") });
}

export default {
  async fetch(request, env) {
    const { pathname: path, searchParams } = new URL(request.url);
    const post = request.method === "POST";
    try {
      if (path === "/admin") return new Response(page, { headers: { "Content-Type": "text/html;charset=utf-8", "X-Frame-Options": "DENY" } });
      if (path.startsWith("/admin/")) return await admin(request, env, path);
      if (path === "/") return new Response("Vycode: email terverifikasi. Kembali ke aplikasi lalu ketuk Masuk.", { headers: { "Content-Type": "text/plain;charset=utf-8" } });
      if (path.startsWith("/auth/") && post) return await auth(request, env, path.slice(6));
      if (path === "/push/unregister" && post) {
        const x = await request.json().catch(() => ({}));
        await sql(env, "delete from tokens where token = $1", [String(x.token || "").slice(0, 400)]);
        return json({ ok: true });
      }
      if (path === "/announcements") return json(await sql(env, "select id, title, body, type, popup, link from announcements order by id desc limit 30"));
      if (path === "/event" && !post) {
        const [s] = await sql(env, "select value from settings where key = 'event'");
        return json({ event: s?.value || "" });
      }
      if (path === "/rewards" && !post) return json(await sql(env, "select id, badge, level from rewards order by level, id"));
      if (path === "/chat" && !post) return json((await sql(env, `select m.id, m.body, m.user_id, p.name, p.verified, p.avatar_v, p.title, ${clubOf("p", env)}, ${isOwner("p", env)} from messages m
        join profiles p on p.id = m.user_id where not p.banned and m.club_id is not distinct from $1::bigint and not exists (select 1 from clubs k where k.id = m.club_id and k.banned) order by m.id desc limit 100`,
        [Number(searchParams.get("club")) || null])).map(withClub));
      if (path === "/clubs" && !post) {
        const viewer = await user(request, env);
        const rows = await sql(env, `select c.id, c.name, c.about, c.owner, array_to_json(c.badges) as badges, c.banned, c.level_override, c.avatar_v,
          (select count(*)::int from members m where m.club_id = c.id) as members,
          (select count(*)::int from messages x where x.club_id = c.id) as chats,
          exists(select 1 from members m where m.club_id = c.id and m.user_id = $1) as joined,
          exists(select 1 from neon_auth."user" u where u.id::text = c.owner and lower(u.email) = lower($2)) as official
          from clubs c where not c.banned or $3::boolean order by official desc, members desc, c.id limit 100`, [viewer?.id || "", String(env.OWNER_EMAIL), !!viewer?.owner]);
        return json(rows.map(({ owner, chats, ...c }) => {
          // Klub buatan pemilik aplikasi otomatis Official dan Terverifikasi
          const own = (c.badges || []).filter((b) => b !== "Official" && b !== "Terverifikasi");
          const verified = c.official || (c.badges || []).includes("Terverifikasi");
          c.badges = [...(c.official ? ["Official"] : []), ...(verified ? ["Terverifikasi"] : []), ...own];
          c.verified = verified;
          const points = chats + c.members * 10;
          const level = c.level_override || levelOf(points);
          const base = 50 * (level - 1) ** 2, next = 50 * level ** 2;
          return { ...c, points, level, next, progress: c.level_override ? 1 : (points - base) / (next - base), mine: viewer?.id === owner, canDelete: viewer?.id === owner || !!viewer?.owner };
        }));
      }
      if (path === "/user" && !post) {
        const p = await profile(env, searchParams.get("id"));
        if (!p) return fail("Pengguna tidak ditemukan", 404);
        const viewer = await user(request, env);
        const f = viewer ? await sql(env, "select 1 from follows where follower = $1 and target = $2", [viewer.id, p.id]) : [];
        return json({ ...p, followed: f.length > 0, self: viewer?.id === p.id });
      }
      if (path === "/avatar" && !post) {
        const [a] = await sql(env, "select avatar from profiles where id = $1 and not banned", [searchParams.get("id")]);
        if (!a?.avatar) return fail("Tidak ada", 404);
        return new Response(Uint8Array.from(atob(a.avatar), (c) => c.charCodeAt(0)), { headers: { "Content-Type": "image/jpeg", "Cache-Control": "public, max-age=86400", "X-Content-Type-Options": "nosniff" } });
      }
      if (path === "/club-avatar" && !post) {
        const [a] = await sql(env, "select avatar from clubs where id = $1 and not banned", [Number(searchParams.get("id")) || 0]);
        if (!a?.avatar) return fail("Tidak ada", 404);
        return new Response(Uint8Array.from(atob(a.avatar), (c) => c.charCodeAt(0)), { headers: { "Content-Type": "image/jpeg", "Cache-Control": "public, max-age=86400", "X-Content-Type-Options": "nosniff" } });
      }
      if (path === "/clubs/members" && !post) return json((await sql(env, `select p.id, p.name, p.verified, p.title, p.avatar_v, ${clubOf("p", env)}, ${isOwner("p", env)}, (k.owner = p.id) as leader
        from members m join profiles p on p.id = m.user_id join clubs k on k.id = m.club_id
        where m.club_id = $1 and not p.banned and not k.banned order by leader desc, p.name limit 200`, [Number(searchParams.get("id")) || 0])).map(withClub));
      if (!post) return fail("Tidak ada", 404);
      const me = await user(request, env);
      if (!me) return fail("Masuk dulu dan verifikasi email", 401);
      if (me.banned) return fail("Akun diblokir", 403);
      if (Number(request.headers.get("Content-Length")) > (path.endsWith("/avatar") ? 90000 : path === "/links" ? 45000 : 4000)) return fail("Terlalu besar", 413);
      const d = await request.json().catch(() => ({}));
      if (path === "/chat") {
        const body = String(d.text || "").trim().slice(0, 500);
        if (!body) return fail("Pesan kosong");
        const [mute] = await sql(env, "select 1 from profiles where id = $1 and muted_until > now()", [me.id]);
        if (mute) return fail("Kamu sedang dibisukan 24 jam karena pelanggaran", 403);
        if (!me.owner && toxic(body)) {
          const [r] = await sql(env, `update profiles set warnings = warnings + 1,
            muted_until = case when (warnings + 1) % 3 = 0 then now() + interval '24 hours' else muted_until end
            where id = $1 returning warnings`, [me.id]);
          const text = r.warnings % 3 === 0 ? "Pesanmu kasar. Kamu dibisukan selama 24 jam." : `Peringatan ${r.warnings % 3}/3: pesanmu mengandung kata kasar dan tidak dikirim.`;
          await warn(env, me.id, text);
          return fail(text, 422);
        }
        const club = Number(d.club) || null;
        if (club && (await sql(env, "select 1 from clubs where id = $1 and banned", [club])).length) return fail("Komunitas ini diblokir", 403);
        if (club && !(await sql(env, "select 1 from members where club_id = $1 and user_id = $2", [club, me.id])).length) return fail("Gabung dulu ke komunitas ini", 403);
        const rows = await sql(env, `insert into messages (user_id, body, club_id) select $1, $2, $3::bigint
          where not exists (select 1 from messages where user_id = $1 and created_at > now() - interval '5 seconds') returning id`, [me.id, body, club]);
        if (!rows.length) return fail("Tunggu 5 detik", 429);
        if (club) {
          const [k] = await sql(env, "select name from clubs where id = $1", [club]);
          await push(env, { topic: `club_${club}` }, { type: "club", club: String(club), from: me.id, title: k.name, body: `${me.name}: ${body.slice(0, 160)}` });
        }
        return json({ ok: true });
      }
      if (path === "/push/register") {
        const token = String(d.token || "");
        if (token.length < 20 || token.length > 400) return fail("Token tidak valid");
        await sql(env, "insert into tokens (token, user_id) values ($1, $2) on conflict (token) do update set user_id = excluded.user_id, at = now()", [token, me.id]);
        const clubs = await sql(env, "select k.id from members m join clubs k on k.id = m.club_id where m.user_id = $1 and not k.banned", [me.id]);
        return json({ id: me.id, clubs: clubs.map((c) => c.id) });
      }
      if (path === "/me") {
        const clubs = await sql(env, "select k.id, k.name from members m join clubs k on k.id = m.club_id where m.user_id = $1 and not k.banned order by k.id", [me.id]);
        return json({ ...(await profile(env, me.id)), email: me.email, owner: me.owner, clubs });
      }
      if (path === "/notices") {
        const notices = await sql(env, "update notices set seen = true where user_id = $1 and not seen returning body", [me.id]);
        return json(notices.map((x) => x.body));
      }
      if (path === "/profile") {
        const name = String(d.name || "").trim().slice(0, 24);
        if (name.length < 2) return fail("Nama minimal 2 huruf");
        if (!me.owner && /zyvex|admin|vycode|moderator/i.test(name.normalize("NFKD"))) return fail("Nama itu tidak boleh dipakai");
        const bio = String(d.bio || "").trim().slice(0, 300);
        const status = String(d.status || "").trim().slice(0, 60);
        const link = String(d.link || "").trim().slice(0, 120);
        if (link && !link.startsWith("https://")) return fail("Tautan harus diawali https://");
        if (!me.owner && toxic([name, bio, status, link].join(" "))) return fail("Jangan pakai kata kasar");
        await sql(env, "update profiles set name = $2, bio = $3, status = $4, link = $5 where id = $1", [me.id, name, bio, status, link]);
        return json({ ok: true });
      }
      if (path === "/clubs/create") {
        const name = String(d.name || "").trim().slice(0, 30), about = String(d.about || "").trim().slice(0, 150);
        if (name.length < 3) return fail("Nama minimal 3 huruf");
        if (!me.owner && (toxic(name + " " + about) || /zyvex|admin|vycode|official/i.test(name.normalize("NFKD")))) return fail("Nama atau isi itu tidak boleh dipakai");
        const [{ n }] = await sql(env, "select count(*)::int as n from clubs where owner = $1", [me.id]);
        if (!me.owner && n >= 3) return fail("Maksimal 3 komunitas per akun");
        const [c] = await sql(env, "insert into clubs (name, about, owner) values ($1, $2, $3) on conflict do nothing returning id", [name, about, me.id]);
        if (!c) return fail("Nama sudah dipakai");
        await sql(env, "insert into members (club_id, user_id) values ($1, $2)", [c.id, me.id]);
        return json({ ok: true });
      }
      if (path === "/clubs/join") {
        if ((await sql(env, "select 1 from clubs where id = $1 and banned", [d.id])).length) return fail("Komunitas ini diblokir", 403);
        const gone = await sql(env, "delete from members where club_id = $1 and user_id = $2 returning 1", [d.id, me.id]);
        if (!gone.length) await sql(env, "insert into members (club_id, user_id) values ($1, $2)", [d.id, me.id]);
        return json({ ok: true });
      }
      if (path === "/clubs/redeem") {
        const [c] = await sql(env, `select (select count(*)::int from members m where m.club_id = c.id) as members,
          (select count(*)::int from messages x where x.club_id = c.id) as chats, c.level_override from clubs c where c.id = $1 and c.owner = $2 and not c.banned`, [d.id, me.id]);
        if (!c) return fail("Hanya pemilik komunitas", 403);
        const [r] = await sql(env, "select badge, level from rewards where id = $1", [d.reward]);
        if (!r) return fail("Hadiah tidak ada", 404);
        if ((c.level_override || levelOf(c.chats + c.members * 10)) < r.level) return fail(`Butuh level ${r.level}`);
        await sql(env, "update clubs set badges = array_append(badges, $2) where id = $1 and not ($2 = any(badges))", [d.id, r.badge]);
        return json({ ok: true });
      }
      if (path === "/clubs/delete") {
        await sql(env, "delete from clubs where id = $1 and (owner = $2 or $3::boolean)", [d.id, me.id, me.owner]);
        return json({ ok: true });
      }
      if (path === "/links") {
        // Terverifikasi boleh lebih dari 50
        const max = me.verified ? 200 : 50;
        const list = Array.isArray(d.links) ? d.links.map((x) => String(x).trim()) : [];
        if (list.length > max) return fail(me.verified ? "Maksimal 200 tautan" : "Maksimal 50 tautan. Akun terverifikasi bisa lebih.");
        if (list.some((x) => x.length > 200 || !/^https:\/\/[^\s]+\.[^\s]+$/.test(x))) return fail("Tautan harus diawali https:// dan tanpa spasi");
        await sql(env, "update profiles set links = $2 where id = $1", [me.id, list.join("\n")]);
        return json({ ok: true });
      }
      if (path === "/clubtag") {
        const club = d.club === null ? null : Number(d.club) || 0;
        await sql(env, "update profiles set club_tag = $2::bigint where id = $1", [me.id, club]);
        return json({ ok: true });
      }
      if (path === "/clubs/avatar") {
        const image = String(d.image || "");
        if (image && (image.length > 80000 || !/^\/9j\/[A-Za-z0-9+/]+=*$/.test(image))) return fail("Foto tidak valid");
        const done = await sql(env, `update clubs set avatar = $2, avatar_v = case when $2::text is null then 0 else avatar_v + 1 end
          where id = $1 and (owner = $3 or $4::boolean) returning 1`, [d.id, image || null, me.id, me.owner]);
        return done.length ? json({ ok: true }) : fail("Hanya pemilik komunitas", 403);
      }
      if (path === "/title") {
        const title = String(d.title || "");
        const p = await profile(env, me.id);
        if (title && (title === "Terverifikasi" || !p.badges.includes(title))) return fail("Badge itu belum kamu punya");
        await sql(env, "update profiles set title = $2 where id = $1", [me.id, title]);
        return json({ ok: true });
      }
      if (path === "/avatar") {
        const image = String(d.image || "");
        // Hanya JPEG kecil; kosong berarti hapus foto
        if (image && (image.length > 80000 || !/^\/9j\/[A-Za-z0-9+/]+=*$/.test(image))) return fail("Foto tidak valid");
        await sql(env, "update profiles set avatar = $2, avatar_v = case when $2::text is null then 0 else avatar_v + 1 end where id = $1", [me.id, image || null]);
        return json({ ok: true });
      }
      if (path === "/follow") {
        if (d.id === me.id) return fail("Itu akunmu sendiri");
        const gone = await sql(env, "delete from follows where follower = $1 and target = $2 returning 1", [me.id, d.id]);
        if (!gone.length) {
          await sql(env, "insert into follows (follower, target) values ($1, $2)", [me.id, d.id]);
          if (!(await limited(env, `follow:${me.id}:${d.id}`, 1, 60))) await pushUser(env, d.id, { type: "follow", title: "Pengikut baru", body: `${me.name} mulai mengikutimu` });
        }
        return json({ ok: true });
      }
      if (path === "/ticket") {
        const body = String(d.text || "").trim().slice(0, 1000);
        if (!body) return fail("Laporan kosong");
        const rows = await sql(env, `insert into tickets (user_id, target_id, body) select $1, $2, $3
          where not exists (select 1 from tickets where user_id = $1 and created_at > now() - interval '1 minute') returning id`, [me.id, d.target || null, body]);
        return rows.length ? json({ ok: true }) : fail("Tunggu 1 menit sebelum melapor lagi", 429);
      }
      if (path === "/chat/report") {
        await sql(env, "insert into reports (message_id, user_id) values ($1, $2) on conflict do nothing", [Number(d.id), me.id]);
        return json({ ok: true });
      }
      if (path === "/account/delete") {
        await sql(env, "delete from profiles where id = $1", [me.id]);
        // Sesi ikut dicabut supaya token lama tidak berlaku lagi
        await sql(env, 'delete from neon_auth.session where "userId"::text = $1', [me.id]).catch((e) => console.error(e));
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
