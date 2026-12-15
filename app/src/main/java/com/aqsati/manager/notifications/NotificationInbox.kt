package com.aqsati.manager.notifications

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class InboxNotification(
    val id: String,
    val title: String,
    val message: String,
    val receivedAt: Long,
    val isRead: Boolean,
    val contractId: Long? = null,
    val personalPurchaseId: Long? = null,
    val installmentId: Long? = null
)

object NotificationInbox {
    private const val FILE = "aqsati_notification_inbox"
    private const val KEY = "items"
    private val lock = Any()

    fun all(context: Context, scope: String): List<InboxNotification> =
        synchronized(lock) { read(context, scope).sortedByDescending { it.receivedAt } }

    fun unreadCount(context: Context, scope: String): Int =
        all(context, scope).count { !it.isRead }

    fun add(
        context: Context,
        scope: String,
        id: String,
        title: String,
        message: String,
        contractId: Long? = null,
        personalPurchaseId: Long? = null,
        installmentId: Long? = null,
        receivedAt: Long = System.currentTimeMillis()
    ): Boolean = synchronized(lock) {
        val items = read(context, scope).toMutableList()
        if (items.any { it.id == id }) return@synchronized false
        items.add(InboxNotification(id, title, message, receivedAt, false, contractId, personalPurchaseId, installmentId))
        write(context, scope, items)
        true
    }

    fun markRead(context: Context, scope: String, id: String) = synchronized(lock) {
        write(context, scope, read(context, scope).map { if (it.id == id) it.copy(isRead = true) else it })
    }

    fun markAllRead(context: Context, scope: String) = synchronized(lock) {
        write(context, scope, read(context, scope).map { if (!it.isRead) it.copy(isRead = true) else it })
    }

    fun delete(context: Context, scope: String, id: String) = synchronized(lock) {
        write(context, scope, read(context, scope).filterNot { it.id == id })
    }

    fun deleteMany(context: Context, scope: String, ids: Set<String>) = synchronized(lock) {
        if (ids.isNotEmpty()) write(context, scope, read(context, scope).filterNot { it.id in ids })
    }

    fun deleteAll(context: Context, scope: String) = synchronized(lock) {
        write(context, scope, emptyList())
    }

    private fun prefs(context: Context, scope: String) =
        context.getSharedPreferences("${FILE}_${scope}", Context.MODE_PRIVATE)

    private fun read(context: Context, scope: String): List<InboxNotification> {
        val raw = prefs(context, scope).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    add(
                        InboxNotification(
                            id = o.getString("id"),
                            title = o.optString("title"),
                            message = o.optString("message"),
                            receivedAt = o.optLong("receivedAt"),
                            isRead = o.optBoolean("isRead"),
                            contractId = if (o.has("contractId") && !o.isNull("contractId")) o.optLong("contractId") else null,
                            personalPurchaseId = if (o.has("personalPurchaseId") && !o.isNull("personalPurchaseId")) o.optLong("personalPurchaseId") else null,
                            installmentId = if (o.has("installmentId") && !o.isNull("installmentId")) o.optLong("installmentId") else null
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun write(context: Context, scope: String, items: List<InboxNotification>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("message", item.message)
                    put("receivedAt", item.receivedAt)
                    put("isRead", item.isRead)
                    put("contractId", item.contractId)
                    put("personalPurchaseId", item.personalPurchaseId)
                    put("installmentId", item.installmentId)
                }
            )
        }
        prefs(context, scope).edit().putString(KEY, array.toString()).apply()
    }
}
