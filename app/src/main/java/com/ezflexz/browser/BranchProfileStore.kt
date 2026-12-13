package com.ezflexz.browser

import android.content.Context
import org.json.JSONObject

/** Display metadata for a branch. The original branch key remains stable so
 * existing cookies, notes, shortcuts and protection continue to belong to it. */
internal class BranchProfileStore(context: Context) {
    data class BranchProfile(
        val name: String,
        val title: String,
        val description: String,
        val avatar: String
    )

    private val prefs = context.getSharedPreferences("ezflexz_branch_profiles", Context.MODE_PRIVATE)

    private fun storageKey(profileId: String, branchKey: String): String =
        "branch_profile_${profileId}_${branchKey}"

    fun get(profileId: String, branchKey: String): BranchProfile {
        val raw = prefs.getString(storageKey(profileId, branchKey), null) ?: return defaults(branchKey)
        return runCatching {
            val value = JSONObject(raw)
            BranchProfile(
                name = value.optString("name", branchKey).take(40),
                title = value.optString("title", "Browser branch").take(48),
                description = value.optString("description", "").take(120),
                avatar = value.optString("avatar", "▣").take(4)
            )
        }.getOrDefault(defaults(branchKey))
    }

    fun update(profileId: String, branchKey: String, profile: BranchProfile) {
        prefs.edit().putString(storageKey(profileId, branchKey), JSONObject()
            .put("name", profile.name.trim().take(40).ifBlank { branchKey })
            .put("title", profile.title.trim().take(48).ifBlank { "Browser branch" })
            .put("description", profile.description.trim().take(120))
            .put("avatar", profile.avatar.take(4))
            .toString()).apply()
    }

    private fun defaults(branchKey: String) = BranchProfile(
        name = branchKey,
        title = if (branchKey.equals("Personal", true)) "Personal browsing" else "Independent browser branch",
        description = "",
        avatar = if (branchKey.equals("Personal", true)) "🙂" else "▣"
    )
}
