package com.ezflexz.browser

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Branch-scoped workspace content.
 *
 * Website sessions are NOT stored here: AndroidX WebKit profiles own cookies,
 * DOM storage and other website state. This store contains only the user's
 * resource links and notes for each branch.
 */
internal class WorkspaceRepository(context: Context) {
    enum class ResourceType { WEBSITE, DRIVE_FOLDER, NOTE_LINK }

    data class Resource(
        val id: String,
        val title: String,
        val url: String,
        val type: ResourceType = ResourceType.WEBSITE
    )

    private val prefs = context.getSharedPreferences("ez_workspace_data", Context.MODE_PRIVATE)

    private fun key(branch: String, suffix: String): String =
        "branch_${digest(branch)}_$suffix"

    private fun digest(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.trim().lowercase().toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }

    fun note(branch: String): String = prefs.getString(key(branch, "note"), "") ?: ""

    fun saveNote(branch: String, value: String): Boolean =
        prefs.edit().putString(key(branch, "note"), value.take(MAX_NOTE_CHARS)).commit()

    fun resources(branch: String): List<Resource> {
        val raw = prefs.getString(key(branch, "resources"), "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val url = item.optString("url").trim()
                    val parsed = runCatching { Uri.parse(url) }.getOrNull()
                    if (title.isBlank() || parsed?.scheme !in WEB_SCHEMES || parsed?.host.isNullOrBlank()) continue
                    val type = runCatching { ResourceType.valueOf(item.optString("type")) }
                        .getOrDefault(ResourceType.WEBSITE)
                    add(Resource(item.optString("id"), title, url, type))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addResource(branch: String, title: String, rawUrl: String, type: ResourceType): Boolean {
        val cleanTitle = title.trim().take(MAX_TITLE_CHARS)
        var cleanUrl = rawUrl.trim()
        if (cleanUrl.isNotEmpty() && !cleanUrl.contains("://")) cleanUrl = "https://$cleanUrl"
        val parsed = runCatching { Uri.parse(cleanUrl) }.getOrNull()
        if (cleanTitle.isBlank() || parsed?.scheme !in WEB_SCHEMES || parsed?.host.isNullOrBlank()) return false

        val current = resources(branch).toMutableList()
        current.removeAll { it.url.equals(cleanUrl, ignoreCase = true) }
        if (current.size >= MAX_RESOURCES) return false
        val id = digest("$branch|$cleanUrl|$cleanTitle")
        current.add(Resource(id, cleanTitle, cleanUrl, type))
        return saveResources(branch, current)
    }

    fun removeResource(branch: String, id: String): Boolean {
        val current = resources(branch)
        return saveResources(branch, current.filterNot { it.id == id })
    }

    private fun saveResources(branch: String, resources: List<Resource>): Boolean {
        val array = JSONArray()
        resources.take(MAX_RESOURCES).forEach { resource ->
            array.put(JSONObject()
                .put("id", resource.id)
                .put("title", resource.title)
                .put("url", resource.url)
                .put("type", resource.type.name))
        }
        return prefs.edit().putString(key(branch, "resources"), array.toString()).commit()
    }

    companion object {
        const val MAX_RESOURCES = 80
        const val MAX_NOTE_CHARS = 20_000
        const val MAX_TITLE_CHARS = 48
        private val WEB_SCHEMES = setOf("http", "https")
    }
}
