package com.ezflexz.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal class BrowserProfileStore(context: Context) {
    data class Profile(
        val id: String,
        val name: String,
        val avatar: String,
        val title: String,
        val bio: String
    )

    private val prefs = context.getSharedPreferences("ezflexz_profile_directory", Context.MODE_PRIVATE)

    fun activeId(): String = prefs.getString("active_profile", "personal") ?: "personal"
    fun setActive(id: String) { prefs.edit().putString("active_profile", id).apply() }

    fun all(): List<Profile> {
        val raw = prefs.getString("profiles", null)
        if (raw == null) {
            val personal = Profile("personal", "Personal", "🙂", "Your space", "My personal browsing")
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
                        id = id,
                        name = name.take(32),
                        avatar = item.optString("avatar", "🙂").take(4),
                        title = item.optString("title", "Your space").take(48),
                        bio = item.optString("bio").take(100)
                    ))
                }
            }.ifEmpty { listOf(Profile("personal", "Personal", "🙂", "Your space", "")) }
        }.getOrDefault(listOf(Profile("personal", "Personal", "🙂", "Your space", "")))
    }

    fun get(id: String): Profile = all().firstOrNull { it.id == id } ?: all().first()

    fun create(name: String, avatar: String, title: String, bio: String): Profile {
        val profile = Profile(UUID.randomUUID().toString().take(12), name.trim().take(32),
            avatar.take(4), title.trim().take(48).ifBlank { "Your space" }, bio.trim().take(100))
        save(all() + profile)
        return profile
    }

    fun update(id: String, name: String, avatar: String, title: String, bio: String) {
        save(all().map {
            if (it.id == id) it.copy(
                name = name.trim().take(32),
                avatar = avatar.take(4),
                title = title.trim().take(48).ifBlank { "Your space" },
                bio = bio.trim().take(100)
            ) else it
        })
    }

    private fun save(profiles: List<Profile>) {
        val array = JSONArray()
        profiles.forEach { p ->
            array.put(JSONObject()
                .put("id", p.id)
                .put("name", p.name)
                .put("avatar", p.avatar)
                .put("title", p.title)
                .put("bio", p.bio))
        }
        prefs.edit().putString("profiles", array.toString()).apply()
    }
}
