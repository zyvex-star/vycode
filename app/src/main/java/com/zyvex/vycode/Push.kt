package com.zyvex.vycode

import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.json.JSONObject
import kotlin.concurrent.thread

// Menerima notifikasi instan, juga saat aplikasi tertutup
class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) = syncPush(applicationContext)

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val prefs = getSharedPreferences("vycode", 0)
        if (!prefs.getBoolean("notify", true)) return
        // Jangan beri tahu pengirim tentang pesannya sendiri
        if (data["from"] != null && data["from"] == prefs.getString("myId", null)) return
        val title = data["title"] ?: return
        val body = data["body"] ?: ""
        val id = when (data["type"]) {
            "news" -> { cardTick++; prefs.edit().putLong("notifiedNews", data["id"]?.toLongOrNull() ?: 0).apply(); 20 }
            "warning" -> 21
            "follow" -> 23
            else -> 1000 + (data["club"]?.toIntOrNull() ?: 0)
        }
        val color = when (data["ntype"] ?: data["type"]) { "success" -> 0xFF30D158; "warning" -> 0xFFFFD60A; "danger" -> 0xFFFF453A; "info" -> 0xFF0A84FF; else -> 0xFFFF7A00 }
        notify(this, id, title, body, color.toInt())
    }
}

// Mendaftarkan HP ini: topik umum, topik klub yang diikuti, dan token milik akun
fun syncPush(c: Context) {
    runCatching {
        createNewsChannel(c)
        val messaging = FirebaseMessaging.getInstance()
        messaging.subscribeToTopic("all")
        messaging.token.addOnSuccessListener { token ->
            thread {
                runCatching {
                    val prefs = c.getSharedPreferences("vycode", 0)
                    val old = prefs.getStringSet("clubTopics", emptySet()).orEmpty()
                    var now = emptySet<String>()
                    if (Secure.get(c, "session").isEmpty()) {
                        Api.call(c, "/push/unregister", JSONObject().put("token", token))
                        prefs.edit().remove("myId").apply()
                    } else {
                        val me = JSONObject(Api.call(c, "/push/register", JSONObject().put("token", token)))
                        prefs.edit().putString("myId", me.getString("id")).putBoolean("pushOk", true).apply()
                        val list = me.getJSONArray("clubs")
                        now = (0 until list.length()).map { "club_${list.getLong(it)}" }.toSet()
                    }
                    (old - now).forEach { messaging.unsubscribeFromTopic(it) }
                    now.forEach { messaging.subscribeToTopic(it) }
                    prefs.edit().putStringSet("clubTopics", now).apply()
                }
            }
        }
    }
}
