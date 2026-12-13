package com.ezflexz.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal class BrowserProfileStore(context: Context) {
    data class Profile(val id: String, val name: String, val avatar: String, val bio: String)
    private val prefs = context.getSharedPreferences("ezflexz_profile_directory", Context.MODE_PRIVATE)

    fun activeId(): String = prefs.getString("active_profile", "personal") ?: "personal"
    fun setActive(id: String) { prefs.edit().putString("active_profile", id).apply() }

    fun all(): List<Profile> {
        val raw = prefs.getString("profiles", null)
        if (raw == null) {
            val personal = Profile("personal", "Personal", "🙂", "My personal browsing")
            save(listOf(personal))
            return listOf(personal)
        }
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val id = item.optString("id")
                    val name = item.optString("name").trim()
                    if (id.isNotBlank() && name.isNotBlank()) add(Profile(
                        id, name.take(32), item.optString("avatar", "🙂").take(4),
                        item.optString("bio").take(100)))
                }
            }.ifEmpty { listOf(Profile("personal", "Personal", "🙂", "")) }
        }.getOrDefault(listOf(Profile("personal", "Personal", "🙂", "")))
    }

    fun get(id: String): Profile = all().firstOrNull { it.id == id } ?: all().first()
    fun create(name: String, avatar: String, bio: String): Profile {
        val profile = Profile(UUID.randomUUID().toString().take(12), name.trim().take(32), avatar.take(4), bio.trim().take(100))
        save(all() + profile)
        return profile
    }
    fun update(id: String, name: String, avatar: String, bio: String) {
        save(all().map { if (it.id == id) it.copy(name=name.trim().take(32), avatar=avatar.take(4), bio=bio.trim().take(100)) else it })
    }
    private fun save(profiles: List<Profile>) {
        val array = JSONArray()
        profiles.forEach { p -> array.put(JSONObject().put("id",p.id).put("name",p.name).put("avatar",p.avatar).put("bio",p.bio)) }
        prefs.edit().putString("profiles", array.toString()).apply()
    }
}
