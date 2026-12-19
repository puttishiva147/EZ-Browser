package com.ezflexz.browser

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.*
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.os.Build
import android.view.WindowInsets
import android.window.OnBackInvokedCallback
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.webkit.WebViewCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.ProfileStore
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import java.util.UUID
import kotlin.math.sin

class MainActivity : androidx.fragment.app.FragmentActivity() {
    private val fg: Int get() = themePalette().text
    private val muted: Int get() = themePalette().muted
    private lateinit var address: EditText
    private lateinit var addressBar: View
    private lateinit var host: FrameLayout
    private lateinit var prefs: android.content.SharedPreferences
    private var statusBarInsetPx: Int = 0
    private var navigationBarInsetPx: Int = 0
    private val navigationItems = mutableListOf<FrameLayout>()
    private val navigationGlyphs = mutableListOf<BrowserNavGlyph>()
    private val navigationDots = mutableListOf<View>()
    private lateinit var tabCountText: TextView
    private lateinit var root: LinearLayout
    private lateinit var top: LinearLayout
    private lateinit var brandHeader: LinearLayout
    private lateinit var bottom: LinearLayout
    private lateinit var navRevealZone: View
    private lateinit var titleText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var chromeReveal: TextView
    private val tabs = mutableListOf<WebView>()
    private val tabPrivate = mutableListOf<Boolean>()
    private val tabHome = mutableListOf<Boolean>()
    private val tabGuardIds = mutableListOf<String>()
    private val ephemeralProfiles = mutableMapOf<WebView, String>()
    private lateinit var branchGuard: BranchGuardStore
    private lateinit var workspaceRepository: WorkspaceRepository
    private var current = 0
    private var pageProgress = 0
    private var homePage = "https://www.google.com"
    private var searchEngine = "Google"
    private var isDesktop = false
    private var isDark = true
    private var accent = Color.WHITE
    private var activeWorkspace = "Default"
    private var activeProfileId = "personal"
    private lateinit var profileStore: BrowserProfileStore
    private data class ProfileTabs(val tabs: List<WebView>, val privateTabs: List<Boolean>, val homeTabs: List<Boolean>, val guardIds: List<String>, val current: Int)
    private val profileTabStates = mutableMapOf<String, ProfileTabs>()
    private var chromeVisible = true
    private var chromeManuallyHidden = false
    private var splitMode = false
    private var splitFirst = 0
    private var splitSecond = 1
    private var backCallback: OnBackInvokedCallback? = null
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingWebPermission: PermissionRequest? = null
    private var splashDismissRunnable: Runnable? = null
    private val fileChooserRequestCode = 502
    private val webPermissionRequestCode = 501
    private var pendingBranchPhotoCallback: ((Uri) -> Unit)? = null
    private var fullscreenCustomView: View? = null
    private var fullscreenCustomViewCallback: WebChromeClient.CustomViewCallback? = null
    private val branchPhotoRequestCode = 605
    private val voiceSearchRequestCode = 606

    private data class BrowserPalette(
        val name: String, val background: Int, val panel: Int, val surface: Int,
        val card: Int, val raised: Int, val chip: Int, val border: Int,
        val text: Int, val muted: Int, val accent: Int
    )

    private fun paletteFor(key: String): BrowserPalette = BrowserPalette(
        "Original Black",
        Color.BLACK,
        Color.parseColor("#111111"),
        Color.parseColor("#151515"),
        Color.parseColor("#171717"),
        Color.parseColor("#202020"),
        Color.parseColor("#303030"),
        Color.parseColor("#383838"),
        Color.WHITE,
        Color.parseColor("#A6A6A6"),
        Color.WHITE
    )

    private fun themePalette(): BrowserPalette {
        val key = if (::prefs.isInitialized) prefs.getString("theme_preset", "midnight") ?: "midnight" else "midnight"
        return paletteFor(key)
    }
    private fun background(): Int = if (::prefs.isInitialized && prefs.getBoolean("amoled", false)) Color.BLACK else themePalette().background
    private fun panel(): Int = themePalette().panel
    private fun surfaceColor(): Int = themePalette().surface
    private fun cardColor(): Int = themePalette().card
    private fun raisedColor(): Int = themePalette().raised
    private fun chipColor(): Int = themePalette().chip
    private fun borderColor(): Int = themePalette().border
    private fun textColor(): Int = fg

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        profileStore = BrowserProfileStore(this)
        cleanupAbandonedPrivateProfiles()
        activeProfileId = profileStore.activeId()
        prefs = if (activeProfileId == "personal") getSharedPreferences("ezflexz_browser", Context.MODE_PRIVATE) else getSharedPreferences("ezflexz_browser_profile_$activeProfileId", Context.MODE_PRIVATE)
        chromeManuallyHidden = prefs.getBoolean("chrome_manually_hidden", false)
        branchGuard = BranchGuardStore(this)
        workspaceRepository = WorkspaceRepository(this)
        isDark = prefs.getBoolean("dark", true)
        accent = themePalette().accent
        isDesktop = prefs.getBoolean("desktop", false)
        searchEngine = prefs.getString("engine", "Google") ?: "Google"
        homePage = prefs.getString("home", "https://www.google.com") ?: "https://www.google.com"
        activeWorkspace = (prefs.getString("workspace_active", "Personal") ?: "Personal").let { if (it == "Default") "Personal" else it }
        prefs.edit().putString("workspace_active", activeWorkspace).apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.setSystemBarsAppearance(
                0,
                android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                (View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        buildUi()
        if (chromeManuallyHidden) setChromeVisible(false)
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = OnBackInvokedCallback { handleSystemBack() }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(0, backCallback!!)
        }
        showBrandSplash()
    }


    private fun showBrandSplash() {
        val decor = window.decorView as? ViewGroup ?: run { continueAfterSplash(); return }
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            isClickable = true
            isFocusable = true
        }
        val stack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val mark = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "EZ Browser official logo"
            alpha = 0f
            scaleX = 0.72f
            scaleY = 0.72f
        }
        stack.addView(mark, LinearLayout.LayoutParams(dp(124), dp(124)))
        val from = TextView(this).apply {
            text = "FROM"
            textSize = 9f
            letterSpacing = 0.34f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.parseColor("#A0A0A0"))
            gravity = Gravity.CENTER
            alpha = 0f
            translationY = dp(10).toFloat()
            includeFontPadding = false
            setPadding(0, dp(10), 0, dp(5))
        }
        stack.addView(from, LinearLayout.LayoutParams(-1, dp(34)))
        val brand = TextView(this).apply {
            text = "EZFLEXZ"
            textSize = 21f
            letterSpacing = 0.16f
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            alpha = 0f
            scaleX = 0.88f
            scaleY = 0.88f
            translationY = dp(8).toFloat()
            includeFontPadding = false
        }
        stack.addView(brand, LinearLayout.LayoutParams(-1, dp(38)))
        overlay.addView(stack, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        decor.addView(overlay, ViewGroup.LayoutParams(-1, -1))
        mark.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(620)
            .setInterpolator(android.view.animation.OvershootInterpolator(0.8f)).withEndAction {
                from.animate().alpha(1f).translationY(0f).setStartDelay(90).setDuration(360)
                    .setInterpolator(android.view.animation.DecelerateInterpolator()).withEndAction {
                        brand.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                            .setDuration(520).setInterpolator(android.view.animation.OvershootInterpolator(0.65f))
                            .withEndAction {
                                brand.animate().scaleX(1.025f).scaleY(1.025f).setDuration(700)
                                    .withEndAction { brand.animate().scaleX(1f).scaleY(1f).setDuration(500).start() }.start()
                                overlay.postDelayed({
                                    overlay.animate().alpha(0f).setDuration(260).withEndAction {
                                        (overlay.parent as? ViewGroup)?.removeView(overlay)
                                        continueAfterSplash()
                                    }.start()
                                }, 850L)
                            }.start()
                    }.start()
            }.start()
    }



    private fun continueAfterSplash() {
        // Every new user must choose a browsing space before entering the browser.
        // Re-prompt after the existing selection session expires.
        val lastSelection = prefs.getLong("branch_last_selected_at", 0L)
        val selectionExpired = System.currentTimeMillis() - lastSelection >= 8L * 60L * 60L * 1000L
        if (selectionExpired) showEntryChooser() else restoreProfileTabs()
    }

    private fun openSelectedBranchHome() {
        tabs.toList().forEach { web -> destroyBrowserWebView(web) }
        tabs.clear(); tabPrivate.clear(); tabHome.clear(); tabGuardIds.clear()
        current = 0; splitMode = false
        prefs.edit().putLong("branch_last_selected_at", System.currentTimeMillis()).apply()
        addTab("ezflexz://home")
    }

    private fun branchMetaStore(profileId: String) =
        if (profileId == "personal") getSharedPreferences("ezflexz_browser", Context.MODE_PRIVATE)
        else getSharedPreferences("ezflexz_browser_profile_$profileId", Context.MODE_PRIVATE)

    private fun branchMeta(profileId: String, branch: String): org.json.JSONObject {
        val all = runCatching { org.json.JSONObject(branchMetaStore(profileId).getString("branch_metadata", "{}") ?: "{}") }.getOrDefault(org.json.JSONObject())
        return all.optJSONObject(branch.lowercase()) ?: org.json.JSONObject().put("name", branch).put("avatar", "◈").put("bio", "").put("photo", "")
    }

    private fun saveBranchMeta(profileId: String, branch: String, name: String, avatar: String, bio: String, photo: String) {
        val store = branchMetaStore(profileId)
        val all = runCatching { org.json.JSONObject(store.getString("branch_metadata", "{}") ?: "{}") }.getOrDefault(org.json.JSONObject())
        all.put(branch.lowercase(), org.json.JSONObject().put("name", name.take(40)).put("avatar", avatar.take(4)).put("bio", bio.take(120)).put("photo", photo))
        store.edit().putString("branch_metadata", all.toString()).apply()
    }

    private fun showEntryChooser() {
        val dialog = android.app.Dialog(this)
        val chosenProfile = activeProfileId
        var chosenBranch = activeWorkspace
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(18)); setBackgroundColor(Color.BLACK) }
        page.addView(TextView(this).apply { text = "EZ Browser"; textSize = 25f; setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
        page.addView(TextView(this).apply { text = "CHOOSE YOUR BROWSING SPACE"; textSize = 9f; letterSpacing = 1.3f; setTextColor(Color.GRAY); setPadding(0, dp(3), 0, dp(20)) })
        page.addView(TextView(this).apply { text = "2. SELECT BRANCH"; textSize = 10f; letterSpacing = 1.1f; setTextColor(Color.GRAY); setPadding(0, dp(16), 0, dp(8)) })
        val branchRows = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP or Gravity.START
        }
        val branchScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, dp(10), 0, dp(10))
            addView(branchRows, FrameLayout.LayoutParams(-2, -2))
        }
        page.addView(branchScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12), 0, 0) }
        val add = TextView(this).apply { text = "+ NEW BRANCH"; textSize = 10f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; background = rounded(Color.parseColor("#242424"), 15f); setPadding(dp(12), dp(15), dp(12), dp(15)) }
        val go = TextView(this).apply { text = "CONTINUE"; textSize = 10f; setTextColor(Color.BLACK); gravity = Gravity.CENTER; background = rounded(Color.WHITE, 15f); setPadding(dp(12), dp(15), dp(12), dp(15)) }
        footer.addView(add, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginEnd = dp(8) })
        footer.addView(go, LinearLayout.LayoutParams(0, dp(50), 1f))
        page.addView(footer)

        fun renderBranches() {
            branchRows.removeAllViews()
            val names = (branchMetaStore(chosenProfile).getStringSet("workspaces", setOf("Personal", "Work")) ?: setOf("Personal", "Work"))
                .toMutableSet().apply { remove("Default"); add("Personal"); add("Work") }
                .sortedWith(compareBy<String> { it != "Personal" }.thenBy { it.lowercase() })
            if (names.none { it == chosenBranch }) chosenBranch = names.firstOrNull() ?: "Personal"
            names.forEach { branch ->
                val meta = branchMeta(chosenProfile, branch)
                val selected = branch == chosenBranch
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    isClickable = true
                    isFocusable = true
                    contentDescription = meta.optString("name", branch) + if (selected) ", selected" else ""
                    setOnClickListener { chosenBranch = branch; renderBranches() }
                }
                val avatarFrame = FrameLayout(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.TRANSPARENT)
                        if (selected) setStroke(dp(3), Color.WHITE)
                        else setStroke(dp(1), Color.parseColor("#454545"))
                    }
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                }
                val avatar = ImageView(this).apply {
                    val photo = meta.optString("photo")
                    if (photo.isNotBlank()) {
                        runCatching { setImageURI(Uri.parse(photo)); imageTintList = null }
                            .onFailure { setImageResource(R.drawable.ic_branch); imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE) }
                    } else {
                        setImageResource(R.drawable.ic_branch)
                        imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                    }
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = rounded(Color.parseColor("#292929"), 999f)
                    clipToOutline = true
                    contentDescription = meta.optString("name", branch) + " profile"
                    setOnClickListener { chosenBranch = branch; renderBranches() }
                }
                avatarFrame.addView(avatar, FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER))
                if (selected) {
                    val selectedMark = TextView(this).apply {
                        text = "✓"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD
                        setTextColor(Color.BLACK); gravity = Gravity.CENTER
                        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
                    }
                    avatarFrame.addView(selectedMark, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.BOTTOM or Gravity.END))
                }
                val edit = TextView(this).apply {
                    text = "✎"; textSize = 10f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#303030")); setStroke(dp(1), Color.BLACK) }
                    contentDescription = "Edit " + meta.optString("name", branch) + " profile"
                    setOnClickListener { showEditBranchProfile(chosenProfile, branch); renderBranches() }
                }
                avatarFrame.addView(edit, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP or Gravity.END))
                tile.addView(avatarFrame, LinearLayout.LayoutParams(dp(82), dp(82)))
                val label = TextView(this).apply {
                    text = meta.optString("name", branch)
                    textSize = 11f
                    setTextColor(if (selected) Color.WHITE else Color.LTGRAY)
                    typeface = Typeface.create(if (selected) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    includeFontPadding = false
                    setPadding(0, dp(8), 0, 0)
                }
                tile.addView(label, LinearLayout.LayoutParams(dp(82), dp(34)))
                branchRows.addView(tile, LinearLayout.LayoutParams(dp(94), -2).apply {
                    marginEnd = dp(8)
                })
            }
        }


        add.setOnClickListener {
            val create = android.app.Dialog(this)
            var photoUri = ""
            val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(22), dp(22), dp(20)); setBackgroundColor(Color.BLACK) }
            form.addView(TextView(this).apply { text = "Create a branch"; textSize = 24f; setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
            form.addView(TextView(this).apply { text = "Give this branch its own identity."; textSize = 12f; setTextColor(Color.GRAY); setPadding(0, dp(7), 0, dp(18)) })
            val photo = ImageView(this).apply { setImageResource(R.drawable.ic_branch); imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE); background = rounded(Color.parseColor("#292929"), 999f); scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true }
            form.addView(photo, LinearLayout.LayoutParams(dp(88), dp(88)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(8) })
            val choosePhoto = TextView(this).apply { text = "ADD PROFILE PHOTO"; textSize = 10f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(dp(12), dp(10), dp(12), dp(14)) }
            form.addView(choosePhoto, LinearLayout.LayoutParams(-1, -2))
            choosePhoto.setOnClickListener {
                pendingBranchPhotoCallback = { uri -> photoUri = uri.toString(); photo.setImageURI(uri) }
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"; addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) }
                startActivityForResult(intent, branchPhotoRequestCode)
            }
            val name = EditText(this).apply { hint = "Branch name"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); isSingleLine = true; background = rounded(Color.parseColor("#202020"), 14f); setPadding(dp(14), dp(12), dp(14), dp(12)) }
            form.addView(name, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(4) })
            val bio = EditText(this).apply { hint = "Description (optional)"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); background = rounded(Color.parseColor("#202020"), 14f); setPadding(dp(14), dp(12), dp(14), dp(12)); minLines = 2; maxLines = 3 }
            form.addView(bio, LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(10) })
            val save = TextView(this).apply { text = "CREATE BRANCH"; textSize = 11f; setTextColor(Color.BLACK); gravity = Gravity.CENTER; background = rounded(Color.WHITE, 14f); setPadding(dp(12), dp(15), dp(12), dp(15)) }
            form.addView(save, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(16) })
            create.setContentView(form); create.show(); create.window?.setBackgroundDrawableResource(android.R.color.transparent); create.window?.setLayout(-1, -1)
            save.setOnClickListener {
                val clean = name.text.toString().trim().take(40)
                val store = branchMetaStore(chosenProfile)
                val names = (store.getStringSet("workspaces", setOf("Personal", "Work")) ?: setOf("Personal", "Work")).toMutableSet()
                if (clean.isBlank() || names.any { it.equals(clean, true) }) Toast.makeText(this, "Enter a unique branch name", Toast.LENGTH_SHORT).show()
                else if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) Toast.makeText(this, "This WebView cannot isolate branch sessions", Toast.LENGTH_LONG).show()
                else {
                    names.add(clean); store.edit().putStringSet("workspaces", names).apply()
                    saveBranchMeta(chosenProfile, clean, clean, "◈", bio.text.toString(), photoUri)
                    chosenBranch = clean; create.dismiss(); renderBranches()
                }
            }
        }
        go.setOnClickListener {
            dialog.dismiss()
            val store = branchMetaStore(chosenProfile)
            if (chosenProfile != activeProfileId) {
                activeProfileId = chosenProfile; profileStore.setActive(chosenProfile); prefs = store
                chromeManuallyHidden = prefs.getBoolean("chrome_manually_hidden", false)
                isDark = prefs.getBoolean("dark", true); accent = Color.WHITE
                isDesktop = prefs.getBoolean("desktop", false)
                searchEngine = prefs.getString("engine", "Google") ?: "Google"
                homePage = prefs.getString("home", "https://www.google.com") ?: "https://www.google.com"
            }
            prefs = store; activeWorkspace = chosenBranch
            prefs.edit().putString("workspace_active", chosenBranch).apply()
            val scope = scopedBranch(chosenBranch)
            if (branchGuard.isProtected(scope)) unlockProtectedScope(scope, "Unlock branch · " + chosenBranch) { openSelectedBranchHome() }
            else openSelectedBranchHome()
        }
        renderBranches()
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setContentView(page); dialog.show()
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(-1, -1)
    }

    private fun showEditBranchProfile(profileId: String, branch: String) {
        val meta = branchMeta(profileId, branch)
        var photoUri = meta.optString("photo")
        val dialog = android.app.Dialog(this)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(20))
            setBackgroundColor(Color.BLACK)
        }
        form.addView(TextView(this).apply {
            text = "Branch profile"; textSize = 23f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        form.addView(TextView(this).apply {
            text = "Update this branch's name, photo and description."
            textSize = 12f; setTextColor(Color.GRAY); setPadding(0, dp(6), 0, dp(16))
        })
        val photo = ImageView(this).apply {
            background = rounded(Color.parseColor("#292929"), 999f)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            if (photoUri.isNotBlank()) setImageURI(Uri.parse(photoUri))
            else { setImageResource(R.drawable.ic_branch); imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE) }
        }
        form.addView(photo, LinearLayout.LayoutParams(dp(92), dp(92)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(4)
        })
        val choosePhoto = TextView(this).apply {
            text = "CHANGE PROFILE PHOTO"; textSize = 10f; setTextColor(Color.WHITE)
            gravity = Gravity.CENTER; setPadding(dp(12), dp(10), dp(12), dp(14))
        }
        form.addView(choosePhoto)
        choosePhoto.setOnClickListener {
            pendingBranchPhotoCallback = { uri ->
                photoUri = uri.toString()
                photo.setImageTintList(null)
                photo.setImageURI(uri)
            }
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(intent, branchPhotoRequestCode)
        }
        val name = EditText(this).apply {
            hint = "Branch name"; setText(meta.optString("name", branch))
            setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); isSingleLine = true
            background = rounded(Color.parseColor("#202020"), 14f)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        form.addView(name, LinearLayout.LayoutParams(-1, dp(54)))
        val bio = EditText(this).apply {
            hint = "Description (optional)"; setText(meta.optString("bio"))
            setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            background = rounded(Color.parseColor("#202020"), 14f)
            setPadding(dp(14), dp(12), dp(14), dp(12)); minLines = 2; maxLines = 3
        }
        form.addView(bio, LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(10) })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val removePhoto = TextView(this).apply {
            text = "REMOVE PHOTO"; textSize = 10f; setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER; setPadding(dp(10), dp(14), dp(10), dp(14))
            setOnClickListener {
                photoUri = ""
                photo.setImageTintList(android.content.res.ColorStateList.valueOf(Color.WHITE))
                photo.setImageResource(R.drawable.ic_branch)
            }
        }
        val save = TextView(this).apply {
            text = "SAVE"; textSize = 11f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
            background = rounded(Color.WHITE, 14f); setPadding(dp(22), dp(14), dp(22), dp(14))
        }
        actions.addView(removePhoto, LinearLayout.LayoutParams(0, dp(50), 1f))
        actions.addView(save, LinearLayout.LayoutParams(0, dp(50), 1f))
        form.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        dialog.setContentView(form); dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(-1, -1)
        save.setOnClickListener {
            val clean = name.text.toString().trim().take(40)
            if (clean.isBlank()) {
                Toast.makeText(this, "Enter a branch name", Toast.LENGTH_SHORT).show()
            } else {
                val isActiveBranch = profileId == activeProfileId && activeWorkspace.equals(branch, true)
                saveBranchMeta(profileId, branch, clean, "◈", bio.text.toString(), photoUri)
                if (!clean.equals(branch, true)) {
                    val store = branchMetaStore(profileId)
                    val names = (store.getStringSet("workspaces", setOf("Personal", "Work")) ?: setOf("Personal", "Work")).toMutableSet()
                    names.remove(branch); names.add(clean)
                    store.edit().putStringSet("workspaces", names).apply()
                    val all = runCatching { org.json.JSONObject(store.getString("branch_metadata", "{}") ?: "{}") }.getOrDefault(org.json.JSONObject())
                    all.remove(branch.lowercase())
                    all.put(clean.lowercase(), org.json.JSONObject().put("name", clean).put("avatar", "◈").put("bio", bio.text.toString().take(120)).put("photo", photoUri))
                    store.edit().putString("branch_metadata", all.toString()).apply()
                    if (isActiveBranch) {
                        activeWorkspace = clean
                        prefs.edit().putString("workspace_active", clean).apply()
                    }
                }
                dialog.dismiss()
                if (isActiveBranch && tabs.getOrNull(current)?.let { tabHome.getOrNull(current) == true } == true) {
                    showActive()
                } else if (isActiveBranch) {
                    // Keep the active branch identity in sync even while viewing a website tab.
                    showActive()
                }
                Toast.makeText(this, "Branch profile updated", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun branchTabsKey(branch: String, suffix: String) =
        "branch_tabs_${branch.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_")}_$suffix"

    private fun persistProfileTabs() {
        val array = org.json.JSONArray()
        var persistedCurrent = 0
        var persistedIndex = 0
        tabs.forEachIndexed { index, web ->
            if (tabPrivate.getOrNull(index) != true) {
                val isHome = tabHome.getOrNull(index) == true
                val url = if (isHome) "ezflexz://home" else web.url?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                if (url != null) {
                    if (index == current) persistedCurrent = persistedIndex
                    array.put(org.json.JSONObject()
                        .put("url", url)
                        .put("home", isHome)
                        .put("guard", tabGuardIds.getOrNull(index) ?: ""))
                    persistedIndex++
                }
            }
        }
        prefs.edit()
            .putString(branchTabsKey(activeWorkspace, "state"), array.toString())
            .putInt(branchTabsKey(activeWorkspace, "current"), persistedCurrent.coerceAtLeast(0))
            .apply()
    }

    private fun cleanupAbandonedPrivateProfiles() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return
        runCatching {
            ProfileStore.getInstance().allProfileNames
                .filter { it.startsWith("ezflexz_private_") }
                .forEach { name -> runCatching { ProfileStore.getInstance().deleteProfile(name) } }
        }
    }

    private fun destroyBrowserWebView(web: WebView) {
        runCatching { web.stopLoading() }
        runCatching { web.onPause() }
        runCatching { web.destroy() }
        ephemeralProfiles.remove(web)?.let { profileName ->
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                runCatching { ProfileStore.getInstance().deleteProfile(profileName) }
            }
        }
    }

    private fun discardCurrentBranchWebViews() {
        host.removeAllViews()
        tabs.toList().forEach { web -> destroyBrowserWebView(web) }
        tabs.clear()
        tabPrivate.clear()
        tabHome.clear()
        tabGuardIds.clear()
        current = 0
        splitMode = false
    }

    private fun restoreProfileTabs() {
        val raw = prefs.getString(branchTabsKey(activeWorkspace, "state"), null)
        if (raw.isNullOrBlank()) { addTab("ezflexz://home"); return }
        val saved = runCatching { org.json.JSONArray(raw) }.getOrNull()
        if (saved == null || saved.length() == 0) { addTab("ezflexz://home"); return }
        val limit = minOf(saved.length(), MAX_TABS)
        for (i in 0 until limit) {
            val item = saved.optJSONObject(i) ?: continue
            val url = item.optString("url", "ezflexz://home")
            if (url == "ezflexz://home" || url.startsWith("https://") || url.startsWith("http://")) {
                addTab(url)
                val savedGuard = item.optString("guard", "")
                if (savedGuard.isNotBlank() && tabGuardIds.isNotEmpty()) tabGuardIds[tabGuardIds.lastIndex] = savedGuard
            }
        }
        if (tabs.isEmpty()) addTab("ezflexz://home")
        current = prefs.getInt(branchTabsKey(activeWorkspace, "current"), 0).coerceIn(0, tabs.lastIndex)
        showActive()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // One consistent rounded language across the entire browser UI.
    // Small controls become soft capsules/circles; cards keep generous rounded corners.
    private fun rounded(color: Int, radius: Float = 24f): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(maxOf(22, radius.toInt())).toFloat() }

    private fun buildUi() {
        val homeBackdrop = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#0B0B0F"), Color.parseColor("#101018"))
        )
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = homeBackdrop
            clipChildren = false
            clipToPadding = false
        }
        // Keep the content edge-to-edge. Only the non-Home browser toolbar receives
        // the status-bar inset; Home applies it to its own header.
        root.setOnApplyWindowInsetsListener { view, insets ->
            val left: Int
            val topInset: Int
            val right: Int
            val bottomInset: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                left = bars.left
                topInset = bars.top
                right = bars.right
                bottomInset = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                run {
                    left = insets.systemWindowInsetLeft
                    topInset = insets.systemWindowInsetTop
                    right = insets.systemWindowInsetRight
                    bottomInset = insets.systemWindowInsetBottom
                }
            }
            statusBarInsetPx = topInset
            navigationBarInsetPx = bottomInset
            view.setPadding(left, 0, right, bottomInset)
            if (::top.isInitialized) {
                top.setPadding(dp(14), topInset + dp(6), dp(14), dp(5))
            }
            insets
        }
        top = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(14),dp(6),dp(14),dp(5)); setBackgroundColor(Color.TRANSPARENT) }
        brandHeader = LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
            setPadding(2, 2, 2, 5)
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            contentDescription = "EZ Browser official logo"
            background = rounded(Color.parseColor("#161616"), 14f)
            elevation = dp(5).toFloat()
        }
        brandHeader.addView(logo,LinearLayout.LayoutParams(dp(42),dp(42)))
        val info=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(11),0,0,0) }
        titleText=TextView(this).apply { text="EZ Browser"; textSize=17f; setTextColor(textColor()); typeface=Typeface.create("sans-serif-medium", Typeface.NORMAL); maxLines=1; isSingleLine=true; ellipsize=android.text.TextUtils.TruncateAt.END; includeFontPadding=false }
        info.addView(titleText)
        brandHeader.addView(info,LinearLayout.LayoutParams(0,-2,1f))
        top.addView(brandHeader)
        val bar=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(10),0,dp(6),0); background=rounded(surfaceColor(),15f)
            contentDescription = "Search or enter a website address"
        }
        bar.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_search)
            imageTintList = android.content.res.ColorStateList.valueOf(muted)
            contentDescription = "Search"
        }, LinearLayout.LayoutParams(dp(28), dp(48)))
        address=EditText(this).apply { hint="Search or enter website";setHintTextColor(muted);setTextColor(textColor());textSize=14f;isSingleLine=true;maxLines=1;includeFontPadding=false;gravity=Gravity.CENTER_VERTICAL or Gravity.START;imeOptions=EditorInfo.IME_ACTION_GO;setPadding(dp(8),0,dp(6),0);background=null }
        address.setOnEditorActionListener{_,act,_->if(act==EditorInfo.IME_ACTION_GO||act==EditorInfo.IME_ACTION_DONE){navigate(address.text.toString());true}else false}
        address.minHeight=dp(48)
        bar.addView(address,LinearLayout.LayoutParams(0,dp(46),1f))
        bar.addView(FrameLayout(this).apply {
            background = rounded(raisedColor(), 999f)
            isClickable = true; isFocusable = true
            contentDescription = "Reload page"
            setOnClickListener { active()?.reload() }
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_refresh)
                imageTintList = android.content.res.ColorStateList.valueOf(accent)
            }, FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(4) })
        // A hide-bars control stays available on every website, not only the Home screen.
        bar.addView(FrameLayout(this).apply {
            background = rounded(raisedColor(), 999f)
            isClickable = true; isFocusable = true
            contentDescription = "Hide browser bars"
            setOnClickListener { setChromeVisible(false, userInitiated = true) }
            addView(TextView(this@MainActivity).apply {
                text = "⌑"; textSize = 20f; gravity = Gravity.CENTER
                setTextColor(accent); includeFontPadding = false
            }, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginStart = dp(3); marginEnd = dp(2) })
        addressBar = bar
        val bp=LinearLayout.LayoutParams(-1,dp(48));bp.topMargin=dp(7);top.addView(bar,bp)
        progressBar=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{max=100;progress=0;progressTintList=android.content.res.ColorStateList.valueOf(accent)}
        top.addView(progressBar,LinearLayout.LayoutParams(-1,dp(2)));root.addView(top)
        host=FrameLayout(this);root.addView(host,LinearLayout.LayoutParams(-1,0,1f))
        chromeReveal = TextView(this).apply {
            text = "⌃  SHOW BARS"
            textSize = 10f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(fg); gravity = Gravity.CENTER
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = rounded(themePalette().surface, 18f)
            elevation = dp(14).toFloat()
            contentDescription = "Show browser bars"
            visibility = View.GONE
            setOnClickListener { setChromeVisible(true, userInitiated = true) }
        }
        host.addView(chromeReveal, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(12); marginEnd = dp(12)
        })
        navigationItems.clear()
        navigationGlyphs.clear()
        navigationDots.clear()
        bottom=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER
            setPadding(dp(4), 0, dp(4), 0)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#121217"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#1F1F26"))
            }
            elevation = dp(2).toFloat()
            clipToOutline = true
        }
        fun nav(action: String, description: String, fn: () -> Unit) {
            val glyph = BrowserNavGlyph(this, action)
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.WHITE)
                }
                alpha = 0f
                scaleX = 0.5f
                scaleY = 0.5f
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val visual = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = false
                isFocusable = false
                addView(glyph, LinearLayout.LayoutParams(dp(22), dp(22)))
                addView(View(this@MainActivity), LinearLayout.LayoutParams(1, dp(4)))
                addView(dot, LinearLayout.LayoutParams(dp(4), dp(4)))
            }
            val rippleMask = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
            val ripple = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Color.argb(20, 255, 255, 255)),
                null,
                rippleMask
            )
            val item = FrameLayout(this).apply {
                minimumWidth = dp(48)
                minimumHeight = dp(48)
                isClickable = true
                isFocusable = true
                background = ripple
                contentDescription = description
                addView(visual, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
                setOnClickListener {
                    if (isEnabled) {
                        if (prefs.getBoolean("haptics", true)) performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                        revealNavigationBar()
                        fn()
                    }
                }
            }
            navigationItems.add(item)
            navigationGlyphs.add(glyph)
            navigationDots.add(dot)
            bottom.addView(item, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        nav("Back", "Back") { active()?.let { if (it.canGoBack()) it.goBack() } }
        nav("Forward", "Forward") { active()?.let { if (it.canGoForward()) it.goForward() } }
        nav("Home", "Home") { openHome() }
        nav("New tab", "New tab") { addTab("ezflexz://home") }
        nav("Tabs", "Tabs, ${tabs.size} open") { showTabs() }
        nav("Menu", "Menu") { menu() }
        tabCountText = TextView(this).apply {
            textSize = 11f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            includeFontPadding = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        (navigationGlyphs[4] as BrowserNavGlyph).overlayCount = tabCountText
        updateNavigationState()
        setContentView(root)
        navRevealZone=View(this).apply {
            setBackgroundColor(Color.TRANSPARENT); isClickable=false
            contentDescription="Swipe up or tap bottom edge to show navigation bar"
            var downY=0f
            setOnTouchListener { _, event ->
                when(event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { downY=event.rawY; true }
                    android.view.MotionEvent.ACTION_UP -> { if(downY-event.rawY>dp(10)) revealNavigationBar(); true }
                    android.view.MotionEvent.ACTION_CANCEL -> true
                    else -> true
                }
            }
            setOnClickListener { revealNavigationBar() }
        }
        host.addView(navRevealZone,FrameLayout.LayoutParams(-1,dp(44),Gravity.BOTTOM))
        host.addView(bottom, FrameLayout.LayoutParams(-1, dp(56), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { leftMargin=dp(16); rightMargin=dp(16); bottomMargin=dp(12) })
        scheduleNavigationAutoHide()
        top.setOnClickListener { setChromeVisible(true, userInitiated = true) }
    }

    private inner class BrowserNavGlyph(context: Context, private val action: String) : View(context) {
        private var tint = Color.parseColor("#7A7A85")
        var overlayCount: TextView? = null
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint
            style = Paint.Style.STROKE
            strokeWidth = resources.displayMetrics.density * 1.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        fun animateTint(target: Int) {
            if (tint == target) return
            val start = tint
            android.animation.ValueAnimator.ofArgb(start, target).apply {
                duration = 150L
                addUpdateListener { p.color = it.animatedValue as Int; tint = p.color; invalidate() }
                start()
            }
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val u = minOf(width, height).toFloat() / 24f
            canvas.save()
            canvas.translate(width / 2f - 12f * u, height / 2f - 12f * u)
            canvas.scale(u, u)
            when (action) {
                "Back" -> { canvas.drawLine(14f, 5f, 7f, 12f, p); canvas.drawLine(7f, 12f, 14f, 19f, p); canvas.drawLine(7f, 12f, 21f, 12f, p) }
                "Forward" -> { canvas.drawLine(10f, 5f, 17f, 12f, p); canvas.drawLine(17f, 12f, 10f, 19f, p); canvas.drawLine(3f, 12f, 17f, 12f, p) }
                "Home" -> {
                    val q = android.graphics.Path().apply {
                        moveTo(3f, 11f); lineTo(12f, 3.5f); lineTo(21f, 11f)
                        moveTo(5.5f, 10f); lineTo(5.5f, 20f); lineTo(10f, 20f)
                        lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 20f)
                        lineTo(18.5f, 20f); lineTo(18.5f, 10f)
                    }
                    canvas.drawPath(q, p)
                }
                "New tab" -> { canvas.drawLine(12f, 5f, 12f, 19f, p); canvas.drawLine(5f, 12f, 19f, 12f, p) }
                "Tabs" -> {
                    val rect = android.graphics.RectF(1f, 1f, 23f, 23f)
                    p.style = Paint.Style.STROKE
                    canvas.drawRoundRect(rect, 6f, 6f, p)
                    // Draw the tab badge directly on this canvas. A TextView must not be
                    // manually measured/la[id] out and drawn while it has no parent LayoutParams:
                    // Android 16 can crash in TextView.checkForRelayout() in that state.
                    if (overlayCount != null) {
                        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = tint
                            textAlign = Paint.Align.CENTER
                            textSize = 8.5f
                            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                            style = Paint.Style.FILL
                        }
                        canvas.drawText(if (tabs.size > 9) "9+" else tabs.size.toString(), 12f, 15.2f, badgePaint)
                    }
                }
                else -> {
                    p.style = Paint.Style.FILL
                    canvas.drawCircle(5f, 12f, 2f, p)
                    canvas.drawCircle(12f, 12f, 2f, p)
                    canvas.drawCircle(19f, 12f, 2f, p)
                    p.style = Paint.Style.STROKE
                }
            }
            canvas.restore()
        }
    }

    private fun attachNavigationOverlay() {
        if (!::host.isInitialized || !::bottom.isInitialized) return
        (bottom.parent as? ViewGroup)?.removeView(bottom)
        navRevealZone = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = this@MainActivity.bottom.visibility != View.VISIBLE
            contentDescription = "Swipe up or tap here to show navigation bar"
            var downY = 0f
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { downY = event.rawY; true }
                    android.view.MotionEvent.ACTION_UP -> {
                        val swipeUp = downY - event.rawY > dp(10)
                        if (swipeUp || this@MainActivity.bottom.visibility != View.VISIBLE) revealNavigationBar()
                        true
                    }
                    android.view.MotionEvent.ACTION_CANCEL -> true
                    else -> true
                }
            }
            setOnClickListener { revealNavigationBar() }
        }
        host.addView(navRevealZone, FrameLayout.LayoutParams(-1, dp(44), Gravity.BOTTOM))
        host.addView(bottom, FrameLayout.LayoutParams(-1, dp(56), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            leftMargin = dp(16); rightMargin = dp(16); bottomMargin = dp(12)
        })
        bottom.bringToFront()
        if (bottom.visibility != View.VISIBLE) {
            bottom.alpha = 1f
            bottom.translationY = 0f
            bottom.visibility = View.VISIBLE
        }
        scheduleNavigationAutoHide()
    }

    private fun attachChromeReveal() {
        if (!::chromeReveal.isInitialized) return
        (chromeReveal.parent as? ViewGroup)?.removeView(chromeReveal)
        host.addView(chromeReveal, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(12); marginEnd = dp(12)
        })
        chromeReveal.visibility = if (chromeVisible) View.GONE else View.VISIBLE
    }

    private fun active(): WebView? = tabs.getOrNull(current)
    private fun showActiveIfNeeded() { if (::host.isInitialized && current in tabHome.indices) showActive() }
    private fun updateTabCount() {
        updateNavigationState()
    }

    private fun updateNavigationState() {
        if (!::bottom.isInitialized || navigationItems.size != 6) return
        val web = active()
        val canBack = web?.canGoBack() == true
        val canForward = web?.canGoForward() == true
        val enabled = listOf(canBack, canForward, true, true, true, true)
        val descriptions = listOf("Back", "Forward", "Home", "New tab", "Tabs, ${tabs.size} open", "Menu")
        navigationItems.forEachIndexed { index, item ->
            item.isEnabled = enabled[index]
            item.isClickable = enabled[index]
            item.alpha = if (enabled[index]) 1f else 0.4f
            item.contentDescription = descriptions[index]
            item.isSelected = index == 2
            navigationGlyphs[index].animateTint(
                if (!enabled[index]) Color.parseColor("#7A7A85")
                else if (index == 2) Color.WHITE
                else Color.parseColor("#7A7A85")
            )
            val dot = navigationDots[index]
            val showDot = index == 2
            dot.animate().cancel()
            dot.animate().alpha(if (showDot) 1f else 0f)
                .scaleX(if (showDot) 1f else 0.5f)
                .scaleY(if (showDot) 1f else 0.5f)
                .setDuration(150L).start()
        }
        navigationGlyphs.getOrNull(4)?.invalidate()
    }

    @Suppress("SetJavaScriptEnabled")
    private fun addTab(url: String, incognito: Boolean = false) {
        if (tabs.size >= MAX_TABS) {
            Toast.makeText(this, "EZ Browser supports up to $MAX_TABS open tabs. Close a tab to continue.", Toast.LENGTH_LONG).show()
            showTabs()
            return
        }
        if (incognito && !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            Toast.makeText(this, "Private tabs require Android System WebView multi-profile support. Update WebView to use a genuinely isolated private session.", Toast.LENGTH_LONG).show()
            return
        }
        if (!incognito && !activeWorkspace.equals("Personal", true) && !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            AlertDialog.Builder(this).setTitle("Branch isolation unavailable")
                .setMessage("This Android System WebView does not support separate browser profiles. EZ Browser will return to Personal rather than silently sharing cookies or website sessions.")
                .setPositiveButton("OK", null).show()
            activeWorkspace = "Personal"
            prefs.edit().putString("workspace_active", activeWorkspace).apply()
        }
        val web = WebView(this)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            val ephemeralName = if (incognito) "ezflexz_private_" + UUID.randomUUID().toString().replace("-", "") else null
            val webProfile = ephemeralName ?: when {
                activeWorkspace.equals("Personal", true) && activeProfileId == "personal" -> null
                activeWorkspace.equals("Personal", true) -> profileId("personal")
                else -> profileId(activeWorkspace)
            }
            if (webProfile != null) {
                try {
                    WebViewCompat.setProfile(web, webProfile)
                    if (ephemeralName != null) ephemeralProfiles[web] = ephemeralName
                } catch (_: Exception) {
                    runCatching { web.destroy() }
                    Toast.makeText(this, "Could not create an isolated session. Tab was not opened to protect your account data.", Toast.LENGTH_LONG).show()
                    return
                }
            }
        }
        web.setBackgroundColor(background())
        web.setOnScrollChangeListener { _, _, y, _, oldY ->
            if (y > oldY + dp(8)) setChromeVisible(false)
            else if (y < oldY - dp(8)) setChromeVisible(true)
        }
        web.settings.javaScriptEnabled = prefs.getBoolean("javascript", true)
        web.settings.domStorageEnabled = true
        // Delegate credential suggestions to the Android Autofill service where supported.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            web.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
        }
        // OAuth and federated sign-in pages commonly rely on cross-site cookies.
        // Keep this enabled per WebView so identity-provider redirects can complete.
        val profileCookies = if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
            runCatching { WebViewCompat.getProfile(web)?.cookieManager }.getOrNull() else null
        val activeCookies = profileCookies ?: CookieManager.getInstance()
        activeCookies.setAcceptCookie(true)
        activeCookies.setAcceptThirdPartyCookies(web, true)
        // Use the Android WebView provider's Safe Browsing implementation when supported.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            runCatching { WebSettingsCompat.setSafeBrowsingEnabled(web.settings, true) }
        }
        // Allow user-initiated target=_blank / window.open links to create real browser tabs.
        web.settings.setSupportMultipleWindows(true)
        web.settings.javaScriptCanOpenWindowsAutomatically = false
        web.settings.loadsImagesAutomatically = true
        web.settings.allowFileAccess = false
        web.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        web.settings.useWideViewPort = true
        web.settings.loadWithOverviewMode = true
        web.settings.defaultFontSize = prefs.getInt("font", 16)
        applyDesktopSettings(web, isDesktop)
        if (incognito) { web.settings.cacheMode = WebSettings.LOAD_NO_CACHE; web.clearCache(true) }
        web.webViewClient = object : WebViewClient() {
            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url == null) return false
                val parsed = Uri.parse(url)
                if (parsed.scheme == "ezflexz" && parsed.host == "search") { navigate(parsed.getQueryParameter("q") ?: ""); return true }
                if (parsed.scheme == "ezflexz" && parsed.host == "profile") { profileDialog(); return true }
                if (parsed.scheme == "ezflexz" && parsed.host == "hidechrome") { setChromeVisible(false, userInitiated = true); return true }
                if (parsed.scheme == "ezflexz" && parsed.host == "home") { view?.loadDataWithBaseURL("https://ezflexz.local/",homeHtml(),"text/html","UTF-8",null); return true }
                if (parsed.scheme == "http" || parsed.scheme == "https") return false
                return try { startActivity(Intent(Intent.ACTION_VIEW, parsed)); true } catch (_: Exception) { true }
            }
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (!prefs.getBoolean("ad_block_enabled", false)) return super.shouldInterceptRequest(view, request)
                val host = request?.url?.host?.lowercase() ?: return super.shouldInterceptRequest(view, request)
                val blockedHosts = listOf("doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "adnxs.com", "adsrvr.org", "taboola.com", "outbrain.com", "scorecardresearch.com")
                if (blockedHosts.any { host == it || host.endsWith("." + it) }) return WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0)))
                return super.shouldInterceptRequest(view, request)
            }
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) { if(view==active()){address.setText(if(url?.startsWith("data:")==true) "" else url ?: "");progressBar.progress=5} }
            override fun onPageFinished(view: WebView?, url: String?) {
                if (view == active()) { address.setText(if(url?.startsWith("data:")==true) "" else url ?: ""); progressBar.progress=100; updateNavigationState() }
                if (view != null && isDesktop && url?.startsWith("http") == true) applyDesktopViewport(view)
                val tabIndex = if (view == null) -1 else tabs.indexOf(view)
                if (tabIndex >= 0 && url != null && !tabPrivate[tabIndex] && !url.startsWith("data:")) {
                    val h = prefs.getStringSet("history", emptySet())?.toMutableSet() ?: mutableSetOf()
                    h.add(url)
                    prefs.edit().putStringSet("history", h).apply()
                    // Persist after every completed navigation, not only lifecycle callbacks.
                    // This protects the last stable page when Android reclaims the process.
                    persistProfileTabs()
                }
            }
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return false
                if (u.scheme == "ezflexz" && u.host == "search") { navigate(u.getQueryParameter("q") ?: ""); return true }
                if (u.scheme == "ezflexz" && u.host == "profile") { profileDialog(); return true }
                if (u.scheme == "ezflexz" && u.host == "hidechrome") { setChromeVisible(false, userInitiated = true); return true }
                if (u.scheme == "http" || u.scheme == "https") return false
                return try { startActivity(Intent(Intent.ACTION_VIEW, u)); true } catch (_: Exception) { true }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onCloseWindow(window: WebView?) {
                val index = window?.let { tabs.indexOf(it) } ?: -1
                if (index >= 0) runOnUiThread { closeTabAt(index) }
            }
            override fun onShowCustomView(view: View?, callback: WebChromeClient.CustomViewCallback?) {
                if (view == null) { callback?.onCustomViewHidden(); return }
                if (fullscreenCustomView != null) { callback?.onCustomViewHidden(); return }
                fullscreenCustomView = view
                fullscreenCustomViewCallback = callback
                (window.decorView as? ViewGroup)?.addView(view, ViewGroup.LayoutParams(-1, -1))
                window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
            }
            override fun onHideCustomView() {
                fullscreenCustomView?.let { (it.parent as? ViewGroup)?.removeView(it) }
                fullscreenCustomView = null
                fullscreenCustomViewCallback?.onCustomViewHidden()
                fullscreenCustomViewCallback = null
                window.decorView.systemUiVisibility = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) View.SYSTEM_UI_FLAG_LAYOUT_STABLE else (View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
            }
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                if (!isUserGesture || tabs.size >= MAX_TABS || resultMsg == null) return false
                addTab("about:blank")
                val popupWebView = active() ?: return false
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                transport.webView = popupWebView
                resultMsg.sendToTarget()
                return true
            }
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                pageProgress = newProgress
                if (view == active()) progressBar.progress = newProgress
            }
            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (view == active() && !title.isNullOrBlank()) titleText.text = title
            }
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = filePathCallback
                val chooser = try {
                    fileChooserParams?.createIntent()?.apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                    } ?: Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                } catch (_: Exception) {
                    Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                }
                return try {
                    startActivityForResult(Intent.createChooser(chooser, "Choose file"), fileChooserRequestCode)
                    true
                } catch (_: Exception) {
                    pendingFileCallback = null
                    filePathCallback?.onReceiveValue(null)
                    false
                }
            }
            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                runOnUiThread {
                    val requested = request.resources ?: emptyArray()
                    val androidPermissions = mutableListOf<String>()
                    if (requested.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) androidPermissions.add(Manifest.permission.CAMERA)
                    if (requested.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) androidPermissions.add(Manifest.permission.RECORD_AUDIO)
                    if (androidPermissions.isEmpty()) {
                        request.deny()
                    } else {
                        pendingWebPermission?.deny()
                        pendingWebPermission = request
                        val origin = request.origin?.host ?: "This website"
                        val labels = mutableListOf<String>()
                        if (requested.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) labels.add("camera")
                        if (requested.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) labels.add("microphone")
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("Website permission request")
                            .setMessage(origin + " wants access to your " + labels.joinToString(" and ") + ". Allow only if you trust this website.")
                            .setPositiveButton("Continue") { _, _ ->
                                val allowedResources = requested.filter { resource ->
                                    (resource == PermissionRequest.RESOURCE_VIDEO_CAPTURE && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) ||
                                    (resource == PermissionRequest.RESOURCE_AUDIO_CAPTURE && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                                }.toTypedArray()
                                if (androidPermissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
                                    if (allowedResources.isNotEmpty()) request.grant(allowedResources) else request.deny()
                                    if (pendingWebPermission == request) pendingWebPermission = null
                                } else requestPermissions(androidPermissions.toTypedArray(), webPermissionRequestCode)
                            }
                            .setNegativeButton("Deny") { _, _ -> pendingWebPermission = null; request.deny() }
                            .setOnCancelListener { pendingWebPermission = null; request.deny() }
                            .show()
                    }
                }
            }
            override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                if (pendingWebPermission == request) pendingWebPermission = null
            }
        }
        web.setDownloadListener { downloadUrl, userAgent, disposition, mime, _ ->
            try {
                val uri = Uri.parse(downloadUrl)
                require(uri.scheme == "https" || uri.scheme == "http")
                val fileName = URLUtil.guessFileName(downloadUrl, disposition, mime)
                    .replace("/", "_").replace("\\\\", "_").take(180).ifBlank { "download" }
                val request = DownloadManager.Request(uri)
                    .setMimeType(mime?.takeIf { it.isNotBlank() } ?: "application/octet-stream")
                    .addRequestHeader("User-Agent", userAgent ?: web.settings.userAgentString)
                    .addRequestHeader("Accept", "*/*")
                    .setTitle(fileName)
                    .setDescription("Downloading from EZ Browser")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setAllowedOverMetered(true)
                    .setAllowedOverRoaming(false)
                    .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, fileName)
                val sessionCookies = if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    runCatching { WebViewCompat.getProfile(web)?.cookieManager?.getCookie(downloadUrl) }.getOrNull()
                        ?: CookieManager.getInstance().getCookie(downloadUrl)
                } else CookieManager.getInstance().getCookie(downloadUrl)
                sessionCookies?.takeIf { it.isNotBlank() }?.let {
                    request.addRequestHeader("Cookie", it)
                }
                web.url?.takeIf { it.startsWith("http") }?.let {
                    request.addRequestHeader("Referer", it)
                }
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                Toast.makeText(this, "Download started: $fileName", Toast.LENGTH_SHORT).show()
            } catch (error: Exception) {
                Toast.makeText(this, "Download could not start: ${error.message ?: "check connection and storage"}", Toast.LENGTH_LONG).show()
            }
        }
        tabs.add(web); tabPrivate.add(incognito); tabHome.add(url == "ezflexz://home"); tabGuardIds.add(UUID.randomUUID().toString()); current = tabs.lastIndex
        showActive()
        if (url != "ezflexz://home") web.loadUrl(url)
        updateTabCount()
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == voiceSearchRequestCode) {
            if (resultCode == RESULT_OK) {
                val spoken = data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (!spoken.isNullOrBlank()) navigate(spoken)
            }
            return
        }
        if (requestCode == branchPhotoRequestCode) {
            val selected = if (resultCode == RESULT_OK) data?.data else null
            if (selected != null) {
                runCatching { contentResolver.takePersistableUriPermission(selected, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                pendingBranchPhotoCallback?.invoke(selected)
            }
            pendingBranchPhotoCallback = null
            return
        }
        if (requestCode == 604 && resultCode == RESULT_OK) {
            val selected = data?.data
            if (selected != null) {
                runCatching { contentResolver.takePersistableUriPermission(selected, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                prefs.edit().putString("home_wallpaper_uri", selected.toString()).apply()
                showActive()
            }
            return
        }
        if (requestCode == fileChooserRequestCode) {
            val callback = pendingFileCallback ?: return
            pendingFileCallback = null
            val results = if (resultCode == RESULT_OK) {
                val clip = data?.clipData
                when {
                    clip != null -> Array(clip.itemCount) { index -> clip.getItemAt(index).uri }
                    data?.data != null -> arrayOf(data.data!!)
                    else -> null
                }
            } else null
            callback.onReceiveValue(results)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == webPermissionRequestCode) {
            val request = pendingWebPermission ?: return
            pendingWebPermission = null
            val allGranted = grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            val safeResources = (request.resources ?: emptyArray()).filter { resource ->
                (resource == PermissionRequest.RESOURCE_VIDEO_CAPTURE && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) ||
                (resource == PermissionRequest.RESOURCE_AUDIO_CAPTURE && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            }.toTypedArray()
            if (allGranted && safeResources.isNotEmpty()) request.grant(safeResources) else request.deny()
        }
    }

    private fun showActive() {
        updateNavigationState()
        setChromeVisible(true)
        host.removeAllViews()
        tabs.forEach { web -> (web.parent as? ViewGroup)?.removeView(web) }
        if (splitMode && tabs.size >= 2 && splitFirst in tabs.indices && splitSecond in tabs.indices && splitFirst != splitSecond) {
            val split = LinearLayout(this).apply { orientation = if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL; setBackgroundColor(background()) }
            fun pane(index: Int, weight: Float) {
                val shell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(background()) }
                val toolbar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(4), dp(8), dp(4)); background = rounded(panel(), 14f) }
                val title = TextView(this).apply { text = tabs[index].title?.take(24) ?: tabs[index].url ?: "Tab ${index + 1}"; textSize = 11f; setTextColor(fg); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
                toolbar.addView(title, LinearLayout.LayoutParams(0, dp(38), 1f))
                fun action(label: String, run: () -> Unit) { toolbar.addView(TextView(this).apply { text=label; textSize=17f; gravity=Gravity.CENTER; setTextColor(fg); minWidth=dp(38); minHeight=dp(40); isClickable=true; setOnClickListener { run() } }) }
                action("‹") { if (tabs[index].canGoBack()) tabs[index].goBack() }
                action("↻") { tabs[index].reload() }
                action("⤢") { splitMode=false; current=index; showActive() }
                shell.addView(toolbar)
                val page = tabs[index]
                (page.parent as? ViewGroup)?.removeView(page)
                shell.addView(page, LinearLayout.LayoutParams(-1, 0, 1f))
                split.addView(shell, if (split.orientation == LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0, -1, weight) else LinearLayout.LayoutParams(-1, 0, weight))
            }
            pane(splitFirst, 1f)
            pane(splitSecond, 1f)
            host.addView(split, FrameLayout.LayoutParams(-1, -1))
            attachChromeReveal()
            attachNavigationOverlay()
            address.setText(active()?.url ?: "")
            titleText.text = "Split view · 2 pages"
            return
        }
        val showingHome = tabHome.getOrNull(current) == true
        // Native Home owns its own header; hide the empty browser chrome strip on Home.
        top.visibility = if (showingHome) View.GONE else View.VISIBLE
        // Keep the EZ Browser brand mark on the Home screen only; hide it on every browsing page.
        brandHeader.visibility = View.GONE
        addressBar.visibility = if (showingHome) View.GONE else View.VISIBLE
        progressBar.visibility = if (showingHome) View.GONE else View.VISIBLE
        if (showingHome) {
            host.addView(buildNativeHome(), FrameLayout.LayoutParams(-1, -1))
            attachChromeReveal()
            attachNavigationOverlay()
            address.setText("")
            titleText.text = ""
        } else active()?.let {
            host.addView(it, FrameLayout.LayoutParams(-1, -1))
            attachChromeReveal()
            attachNavigationOverlay()
            it.alpha = 0.94f
            it.animate().alpha(1f).setDuration(140).start()
            address.setText(it.url ?: "")
            titleText.text = if (tabPrivate.getOrNull(current) == true) "Private browsing" else (it.title ?: it.url ?: "")
        }
    }

    private fun openHome() {
        if (tabs.isEmpty()) { addTab("ezflexz://home"); return }
        tabHome[current] = true
        active()?.stopLoading()
        showActive()
    }

    private fun buildNativeHome(): View {
        val foreground = Color.WHITE
        val secondary = Color.parseColor("#A6A6A6")
        val page = Color.parseColor("#0B0B0F")
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.TRANSPARENT)
            clipToPadding = false
            // Keep the Home viewport and browser chrome stable while scrolling.
            // Auto-hiding the bars changes the available viewport height and
            // causes the Home content to jump as the scroll position is recalculated.
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(68) + navigationBarInsetPx)
        }
        fun label(value: String, size: Float, color: Int = foreground, bold: Boolean = false) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                includeFontPadding = false
                if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
            }
        fun glass(radius: Float = 24f): android.graphics.drawable.Drawable =
            rounded(Color.parseColor("#111111"), radius).apply {
                setStroke(dp(1), Color.parseColor("#363636"))
            }

        // Compact home identity row: official app mark, product name, active branch and chrome control.
        val homeHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), statusBarInsetPx + dp(4), dp(20), dp(4))
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
        }
        val homeLogo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            contentDescription = "EZ Browser official logo"
            background = rounded(Color.parseColor("#171717"), 999f)
        }
        homeHeader.addView(homeLogo, LinearLayout.LayoutParams(dp(38), dp(38)))
        homeHeader.addView(label("EZ Browser", 15f, foreground, true), LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginStart = dp(9)
        })
        val branchMetaTop = branchMeta(activeProfileId, activeWorkspace)
        val branchAvatar = ImageView(this).apply {
            val photo = branchMetaTop.optString("photo")
            if (photo.isNotBlank()) {
                runCatching { setImageURI(Uri.parse(photo)); imageTintList = null }
                    .onFailure { setImageResource(R.drawable.ic_branch); imageTintList = android.content.res.ColorStateList.valueOf(foreground) }
            } else {
                setImageResource(R.drawable.ic_branch)
                imageTintList = android.content.res.ColorStateList.valueOf(foreground)
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = rounded(Color.parseColor("#16161C"), 999f).apply {
                setStroke(dp(1), Color.parseColor("#24242C"))
            }
            clipToOutline = true
            contentDescription = "Edit branch avatar"
            setOnClickListener { showEditBranchProfile(activeProfileId, activeWorkspace) }
        }
        val branchAvatarTarget = FrameLayout(this).apply {
            addView(branchAvatar, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
            contentDescription = "Edit branch avatar"
        }
        homeHeader.addView(branchAvatarTarget, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(4) })
        val branchTop = TextView(this).apply {
            text = branchMetaTop.optString("name", activeWorkspace)
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(foreground)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(dp(16), 0, dp(16), 0)
            minHeight = dp(40)
            background = rounded(Color.parseColor("#16161C"), 20f).apply {
                setStroke(dp(1), Color.parseColor("#24242C"))
            }
            contentDescription = "Current branch: " + branchMetaTop.optString("name", activeWorkspace)
            setOnClickListener { showEntryChooser() }
        }
        val branchChipTarget = FrameLayout(this).apply {
            addView(branchTop, FrameLayout.LayoutParams(-2, dp(40), Gravity.CENTER))
            contentDescription = branchTop.contentDescription
            setOnClickListener { showEntryChooser() }
        }
        homeHeader.addView(branchChipTarget, LinearLayout.LayoutParams(-2, dp(48)).apply { marginEnd = dp(4) })
        val hideChrome = TextView(this).apply {
            text = "⌑"
            textSize = 20f
            setTextColor(secondary)
            gravity = Gravity.CENTER
            background = rounded(Color.parseColor("#16161C"), 20f).apply {
                setStroke(dp(1), Color.parseColor("#24242C"))
            }
            contentDescription = "Hide top and navigation bars"
            setOnClickListener { setChromeVisible(false, userInitiated = true) }
        }
        val hideChromeTarget = FrameLayout(this).apply {
            addView(hideChrome, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
            contentDescription = "Hide top and navigation bars"
            setOnClickListener { setChromeVisible(false, userInitiated = true) }
        }
        homeHeader.addView(hideChromeTarget, LinearLayout.LayoutParams(dp(48), dp(48)))
        body.addView(homeHeader, LinearLayout.LayoutParams(-1, dp(56) + statusBarInsetPx).apply {
            leftMargin = -dp(20); rightMargin = -dp(20)
        })
        body.addView(View(this).apply { setBackgroundColor(Color.parseColor("#1F1F26")) },
            LinearLayout.LayoutParams(-1, dp(1)).apply {
                leftMargin = -dp(20); rightMargin = -dp(20); bottomMargin = dp(12)
            })

        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val greeting = when (hour) {
            in 5..11 -> "GOOD MORNING"
            in 12..16 -> "GOOD AFTERNOON"
            in 17..21 -> "GOOD EVENING"
            else -> "WELCOME BACK"
        }
        body.addView(label(greeting, 12f, secondary, true).apply {
            letterSpacing = .22f
            setPadding(0, dp(18), 0, dp(12))
        })
        body.addView(label(branchMetaTop.optString("name", activeWorkspace), 40f, foreground, true).apply {
            letterSpacing = -.055f
            setPadding(0, 0, 0, dp(12))
        })
        body.addView(View(this).apply {
            background = rounded(foreground, 999f)
        }, LinearLayout.LayoutParams(dp(112), dp(4)).apply { bottomMargin = dp(22) })

        val search = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = glass(999f)
            setPadding(dp(15), dp(4), dp(15), dp(4))
            isClickable = true
            isFocusable = true
            contentDescription = "Search the web or enter a website"
            setOnClickListener {
                address.requestFocus()
                (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                    .showSoftInput(address, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }
        }
        search.addView(label("⌕", 27f, foreground), LinearLayout.LayoutParams(dp(38), dp(48)))
        search.addView(label("Search or enter URL", 14f, secondary), LinearLayout.LayoutParams(0, -2, 1f))
        search.addView(label("↗", 20f, foreground))
        body.addView(search, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(24) })

        body.addView(label("YOUR SHORTCUTS", 10f, secondary, true).apply {
            letterSpacing = .16f
            setPadding(0, 0, 0, dp(14))
        })
        data class Dock(val name: String, val url: String, val icon: Int)
        val links = mutableListOf(
            Dock("YouTube", "https://youtube.com", R.drawable.brand_youtube),
            Dock("Claude", "https://claude.ai", R.drawable.brand_claude),
            Dock("GitHub", "https://github.com", R.drawable.brand_github),
            Dock("Gmail", "https://mail.google.com", R.drawable.brand_gmail),
            Dock("Google", "https://google.com", R.drawable.brand_google),
            Dock("ChatGPT", "https://chatgpt.com", R.drawable.brand_openai),
            Dock("Drive", "https://drive.google.com", R.drawable.brand_drive),
            Dock("AppKart", "https://appkart-bay.vercel.app/", R.drawable.ic_open_in_new),
            Dock("Add", "", R.drawable.ic_add)
        )
        links.addAll(readPinnedShortcuts().map { Dock(it.first, it.second, R.drawable.ic_open_in_new) })
        val dock = android.widget.GridLayout(this).apply {
            columnCount = 3
            useDefaultMargins = false
            alignmentMode = android.widget.GridLayout.ALIGN_BOUNDS
        }
        links.forEachIndexed { index, item ->
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(dp(3), dp(4), dp(3), dp(4))
                background = rounded(Color.TRANSPARENT, 999f)
                contentDescription = item.name
                setOnClickListener {
                    if (item.name == "Add") createShortcutDialog()
                    else {
                        tabHome[current] = false
                        navigate(item.url)
                    }
                }
            }
            val circle = FrameLayout(this).apply {
                background = rounded(Color.parseColor("#16161C"), 999f).apply {
                    setStroke(dp(1), Color.parseColor("#24242C"))
                }
                elevation = dp(5).toFloat()
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(item.icon)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    imageTintList = if (item.name == "Add") android.content.res.ColorStateList.valueOf(foreground) else null
                    contentDescription = item.name
                }, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER))
            }
            tile.addView(circle, LinearLayout.LayoutParams(dp(56), dp(56)))
            tile.addView(label(item.name, 12f, Color.parseColor("#E6E6EA"), false).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(0, dp(5), 0, 0)
            }, LinearLayout.LayoutParams(-1, -2))
            dock.addView(tile, android.widget.GridLayout.LayoutParams(
                android.widget.GridLayout.spec(index / 3, 1f),
                android.widget.GridLayout.spec(index % 3, 1f)
            ).apply {
                width = 0
                height = dp(86)
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
        body.addView(dock)

        body.addView(label("RECENTLY VISITED", 10f, secondary, true).apply {
            letterSpacing = .16f
            setPadding(0, dp(20), 0, dp(10))
        })
        val visited = (prefs.getStringSet("history", emptySet()) ?: emptySet())
            .filter { it.startsWith("https://") || it.startsWith("http://") }
            .toList().asReversed().take(8)
        if (visited.isEmpty()) {
            body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = rounded(Color.parseColor("#14141A"), 18f).apply {
                    setStroke(dp(1), Color.parseColor("#24242C"))
                }
                addView(label("No browsing history yet", 13f, foreground, true))
                addView(label("Websites you visit will appear here.", 11f, secondary).apply {
                    setPadding(0, dp(5), 0, 0)
                })
            }, LinearLayout.LayoutParams(-1, dp(90)))
        } else {
            val recentStrip = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                clipToPadding = false
            }
            val recentRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, dp(4), 0)
            }
            visited.forEach { url ->
                val uri = Uri.parse(url)
                val domain = uri.host ?: url
                val title = tabs.firstOrNull { it.url == url }?.title?.takeIf { it.isNotBlank() } ?: domain
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = rounded(Color.parseColor("#14141A"), 18f).apply {
                        setStroke(dp(1), Color.parseColor("#24242C"))
                    }
                    isClickable = true
                    isFocusable = true
                    contentDescription = "Open recently visited $title, $domain"
                    setOnClickListener { tabHome[current] = false; navigate(url) }
                }
                val faviconRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val favicon = ImageView(this).apply {
                    setImageResource(R.drawable.ic_open_in_new)
                    imageTintList = android.content.res.ColorStateList.valueOf(secondary)
                    contentDescription = "Website icon"
                }
                faviconRow.addView(favicon, LinearLayout.LayoutParams(dp(20), dp(20)))
                faviconRow.addView(label(domain, 10f, secondary).apply {
                    maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(dp(7), 0, 0, 0)
                }, LinearLayout.LayoutParams(0, -2, 1f))
                card.addView(faviconRow)
                card.addView(label(title, 12f, foreground, true).apply {
                    maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(0, dp(12), 0, 0)
                })
                recentRow.addView(card, LinearLayout.LayoutParams(dp(190), dp(88)).apply {
                    marginEnd = dp(9)
                })
            }
            recentStrip.addView(recentRow)
            body.addView(recentStrip, LinearLayout.LayoutParams(-1, dp(96)))
        }
        scroll.addView(body)
        return FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#0B0B0F"), Color.parseColor("#101018"))
            )
            addView(scroll, FrameLayout.LayoutParams(-1, -1))
        }
    }

    private inner class HomeParticleLayer(context: Context) : View(context) {
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        private val count=18
        private val x=FloatArray(count) { i -> ((i*37+13)%101)/100f }
        private val y=FloatArray(count) { i -> ((i*61+7)%103)/103f }
        private val radius=FloatArray(count) { i -> dp(5 + (i%4)*3).toFloat() }
        private val speed=FloatArray(count) { i -> 0.0018f + (i%6)*0.00055f }
        private val phase=FloatArray(count) { i -> i*0.83f }
        private val shades=intArrayOf(
            Color.rgb(255,72,125), Color.rgb(62,165,255),
            Color.rgb(166,105,255), Color.rgb(255,177,66),
            Color.rgb(48,218,185), Color.rgb(255,95,205), Color.rgb(255,220,92)
        )
        private var attached=false
        private val start=SystemClock.uptimeMillis()

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            attached=true
            invalidate()
        }

        override fun onDetachedFromWindow() {
            attached=false
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if(width<=0 || height<=0) return
            val elapsed=(SystemClock.uptimeMillis()-start).toFloat()
            for(i in 0 until count) {
                val drift=sin(elapsed*0.00022f+phase[i])*dp(13)
                val px=x[i]*width+drift
                val py=((y[i]*height+elapsed*speed[i])%(height+dp(20)))-dp(10)
                paint.color=shades[i%shades.size]
                paint.style=Paint.Style.FILL
                paint.alpha=12
                paint.setShadowLayer(dp(5).toFloat(), 0f, 0f, shades[i%shades.size])
                canvas.drawCircle(px,py,radius[i],paint)
                paint.clearShadowLayer()
                paint.style=Paint.Style.STROKE
                paint.strokeWidth=dp(1).toFloat()
                paint.alpha=32
                canvas.drawCircle(px,py,radius[i],paint)
                paint.style=Paint.Style.FILL
            }
            if(attached) postInvalidateDelayed(48L)
        }
    }

    /**
     * Lightweight physics field for home shortcuts. Bubbles drift independently,
     * bounce off the field edges and softly repel one another on contact.
     */
    private inner class FloatingShortcutField(context: Context) : ViewGroup(context) {
        private val bubbleSize = dp(82)
        private val px = mutableListOf<Float>()
        private val py = mutableListOf<Float>()
        private val vx = mutableListOf<Float>()
        private val vy = mutableListOf<Float>()
        private var ready = false
        private var running = false
        private var lastFrame = 0L
        private val frame = object : Runnable {
            override fun run() {
                if (!running || childCount == 0) return
                val now = SystemClock.uptimeMillis()
                val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame).coerceIn(8L, 32L) / 1000f)
                lastFrame = now
                stepPhysics(dt)
                requestLayout()
                postDelayed(this, 16L)
            }
        }

        fun addBubble(view: View) {
            addView(view, LayoutParams(bubbleSize, bubbleSize))
            val i = childCount - 1
            px.add(0f); py.add(0f)
            val angle = (i * 2.399f)
            val speed = dp(30 + (i % 4) * 7).toFloat()
            vx.add(kotlin.math.cos(angle) * speed)
            vy.add(kotlin.math.sin(angle) * speed)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val h = MeasureSpec.getSize(heightMeasureSpec)
            setMeasuredDimension(w, h)
            for (i in 0 until childCount) getChildAt(i).measure(
                MeasureSpec.makeMeasureSpec(bubbleSize, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(bubbleSize, MeasureSpec.EXACTLY)
            )
            if (!ready && w > 0 && h > 0) {
                val cols = maxOf(1, w / dp(92))
                for (i in 0 until childCount) {
                    val col = i % cols
                    val row = i / cols
                    px[i] = (col * dp(91) + dp(5)).toFloat().coerceAtMost((w - bubbleSize).coerceAtLeast(0).toFloat())
                    py[i] = (row * dp(76) + dp(5)).toFloat().coerceAtMost((h - bubbleSize).coerceAtLeast(0).toFloat())
                }
                ready = true
            }
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            for (i in 0 until childCount) {
                val left = px[i].toInt().coerceIn(0, (width - bubbleSize).coerceAtLeast(0))
                val top = py[i].toInt().coerceIn(0, (height - bubbleSize).coerceAtLeast(0))
                getChildAt(i).layout(left, top, left + bubbleSize, top + bubbleSize)
            }
        }

        private fun stepPhysics(dt: Float) {
            val maxX = (width - bubbleSize).coerceAtLeast(0).toFloat()
            val maxY = (height - bubbleSize).coerceAtLeast(0).toFloat()
            for (i in 0 until childCount) {
                px[i] += vx[i] * dt
                py[i] += vy[i] * dt
                if (px[i] < 0f) { px[i] = 0f; vx[i] = kotlin.math.abs(vx[i]) }
                if (px[i] > maxX) { px[i] = maxX; vx[i] = -kotlin.math.abs(vx[i]) }
                if (py[i] < 0f) { py[i] = 0f; vy[i] = kotlin.math.abs(vy[i]) }
                if (py[i] > maxY) { py[i] = maxY; vy[i] = -kotlin.math.abs(vy[i]) }
            }
            val minDistance = bubbleSize * 0.88f
            for (i in 0 until childCount) for (j in i + 1 until childCount) {
                val dx = (px[j] + bubbleSize / 2f) - (px[i] + bubbleSize / 2f)
                val dy = (py[j] + bubbleSize / 2f) - (py[i] + bubbleSize / 2f)
                val distance = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.1f)
                if (distance < minDistance) {
                    val nx = dx / distance
                    val ny = dy / distance
                    val overlap = (minDistance - distance) * 0.5f
                    px[i] -= nx * overlap; py[i] -= ny * overlap
                    px[j] += nx * overlap; py[j] += ny * overlap
                    val relative = (vx[i] - vx[j]) * nx + (vy[i] - vy[j]) * ny
                    if (relative > 0f) {
                        vx[i] -= relative * nx
                        vy[i] -= relative * ny
                        vx[j] += relative * nx
                        vy[j] += relative * ny
                    }
                    vx[i] *= 0.985f; vy[i] *= 0.985f
                    vx[j] *= 0.985f; vy[j] *= 0.985f
                }
            }
            val speedLimit = dp(58).toFloat()
            for (i in 0 until childCount) {
                vx[i] = vx[i].coerceIn(-speedLimit, speedLimit)
                vy[i] = vy[i].coerceIn(-speedLimit, speedLimit)
                px[i] = px[i].coerceIn(0f, maxX)
                py[i] = py[i].coerceIn(0f, maxY)
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            running = true
            lastFrame = 0L
            removeCallbacks(frame)
            post(frame)
        }

        override fun onDetachedFromWindow() {
            running = false
            removeCallbacks(frame)
            super.onDetachedFromWindow()
        }
    }

    private fun homePersonalizeDialog() {
        val options=arrayOf("Midnight landscape","Ocean blue","Aurora dusk","Warm sunset","Choose photo wallpaper")
        AlertDialog.Builder(this).setTitle("Personalize EZ Browser").setItems(options){_,which->
            if(which<4){prefs.edit().putInt("home_wallpaper",which).apply();showActive()}
            else { val pick=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="image/*";addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)};startActivityForResult(pick,604) }
        }.show()
    }

    private fun readPinnedShortcuts(): List<Pair<String, String>> {
        return (prefs.getStringSet("quick_access", emptySet()) ?: emptySet()).mapNotNull { entry ->
            val split = entry.indexOf('|')
            if (split <= 0 || split >= entry.lastIndex) null else {
                val title = entry.substring(0, split).trim()
                val url = entry.substring(split + 1).trim()
                if (title.isNotEmpty() && (url.startsWith("https://") || url.startsWith("http://"))) title to url else null
            }
        }.distinctBy { it.second }
    }

    private fun savePinnedShortcut(title: String, rawUrl: String): Boolean {
        val cleanTitle = title.trim().take(24)
        var cleanUrl = rawUrl.trim()
        if (cleanUrl.isNotEmpty() && !cleanUrl.contains("://")) cleanUrl = "https://$cleanUrl"
        val parsed = runCatching { Uri.parse(cleanUrl) }.getOrNull()
        if (cleanTitle.isBlank() || parsed?.host.isNullOrBlank() || parsed?.scheme !in listOf("http", "https")) return false
        val saved = (prefs.getStringSet("quick_access", emptySet()) ?: emptySet()).toMutableSet()
        saved.removeAll { it.substringAfter("|", "") == cleanUrl }
        saved.add("$cleanTitle|$cleanUrl")
        if (!prefs.edit().putStringSet("quick_access", saved).commit()) return false
        if (tabs.isNotEmpty() && tabHome.getOrNull(current) == true) showActive()
        Toast.makeText(this, "Pinned $cleanTitle to Home", Toast.LENGTH_SHORT).show()
        return true
    }

    private fun createShortcutDialog() {
        val name = EditText(this).apply { hint = "Shortcut name"; setTextColor(fg); setHintTextColor(muted); setSingleLine(true) }
        val url = EditText(this).apply {
            hint = "Website address"; setTextColor(fg); setHintTextColor(muted); setSingleLine(true)
            setText(active()?.url?.takeIf { it.startsWith("http") } ?: "")
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), dp(4))
            addView(name, LinearLayout.LayoutParams(-1, dp(54)))
            addView(url, LinearLayout.LayoutParams(-1, dp(54)))
        }
        val dialog = AlertDialog.Builder(this).setTitle("Pin website to Home")
            .setMessage("Enter a shortcut name and website address. example.com is accepted.")
            .setView(fields).setPositiveButton("Pin", null).setNegativeButton("Cancel", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (savePinnedShortcut(name.text.toString(), url.text.toString())) dialog.dismiss()
                else Toast.makeText(this, "Enter a name and valid website address", Toast.LENGTH_LONG).show()
            }
        }
        dialog.show()
    }

    private fun homeHtml(): String {
        val bg = String.format("#%06X", 0xFFFFFF and background())
        val card = String.format("#%06X", 0xFFFFFF and cardColor())
        val fg = String.format("#%06X", 0xFFFFFF and textColor())
        val mutedHtml = String.format("#%06X", 0xFFFFFF and muted)
        val ac=String.format("#%06X",0xFFFFFF and accent)
        return """
        <html><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
        *{box-sizing:border-box}body{margin:0;padding:25px 18px;background:$bg;color:$fg;font-family:Arial}
        .eyebrow{font-size:11px;color:$mutedHtml;letter-spacing:2px;font-weight:bold;margin-top:10px}
        h1{font-size:32px;line-height:1.1;margin:10px 0 8px;letter-spacing:-1px}.sub{font-size:13px;color:$mutedHtml;margin-bottom:24px}
        form{display:flex;align-items:center;gap:8px;padding:7px;background:$card;border:1px solid ${ac}66;border-radius:17px;min-height:64px;width:100%}input{flex:1;width:0;min-width:0;background:transparent;color:$fg;border:0;outline:0;padding:12px 10px;font-size:16px}button{border:0;background:$ac;color:white;border-radius:13px;padding:0 18px;font-weight:bold;min-height:50px;min-width:92px;font-size:14px;touch-action:manipulation}
        .heading{display:flex;justify-content:space-between;margin:27px 2px 13px;font-size:14px;font-weight:bold}.heading small{color:$mutedHtml;font-size:10px}
        .grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:13px}.tile{background:$card;border:1px solid ${ac}22;border-radius:18px;text-decoration:none;color:$fg;text-align:center;padding:18px 10px;min-height:112px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:9px;touch-action:manipulation}.ico{display:block;font-size:27px;line-height:1.2}.name{font-size:14px;font-weight:bold}.tile:active{transform:scale(.98);border-color:$ac}@media(min-width:600px){.grid{grid-template-columns:repeat(3,minmax(0,1fr))}}
        .home-controls{display:flex;gap:12px;margin-top:22px}
        .home-control{flex:1;display:flex;align-items:center;justify-content:center;gap:9px;min-height:54px;padding:10px 12px;border-radius:15px;background:$card;border:1px solid #383838;color:$fg;text-decoration:none;font-size:12px;font-weight:700}
        .home-control svg{width:19px;height:19px;stroke:$fg;fill:none;stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round}
        .workspace{margin-top:15px;padding:16px;border-radius:17px;background:$card;border:1px solid #383838}
        .workspace b{font-size:14px}.workspace p{font-size:12px;color:$mutedHtml;margin:7px 0 0}
        .foot{text-align:center;color:$mutedHtml;font-size:10px;letter-spacing:1px;margin-top:27px}
        </style></head><body><div class="eyebrow">WELCOME TO</div><h1>Browse beyond.<br><span style="color:$ac">EZ Browser.</span></h1>
        <div class="sub">Your space for work, discovery and everything online.</div>
        <form action="ezflexz://search" method="get"><input name="q" type="search" placeholder="Search anything or enter a URL" autocomplete="off"><button type="submit">Search</button></form>
        <div class="heading">Quick access <small>YOUR EVERYDAY WEB</small></div><div class="grid">
        <a class="tile" href="https://www.google.com"><span class="ico">⌕</span><span class="name">Google</span></a>
        <a class="tile" href="https://www.youtube.com"><span class="ico">▶</span><span class="name">YouTube</span></a>
        <a class="tile" href="https://chatgpt.com"><span class="ico">✦</span><span class="name">ChatGPT</span></a>
        <a class="tile" href="https://claude.ai"><span class="ico">✳</span><span class="name">Claude</span></a>
        <a class="tile" href="https://app.netlify.com/"><span class="ico">◆</span><span class="name">Netlify dashboard</span></a>
        <a class="tile" href="https://vercel.com/dashboard"><span class="ico">▲</span><span class="name">Vercel</span></a></div>
        <div class="home-controls">
        <a class="home-control" href="ezflexz://profile"><svg viewBox="0 0 24 24"><circle cx="12" cy="8" r="3.5"/><path d="M4.5 20c.8-4 3.2-6 7.5-6s6.7 2 7.5 6"/></svg><span>Profile &amp; Branch</span></a>
        <a class="home-control" href="ezflexz://hidechrome"><svg viewBox="0 0 24 24"><path d="M3 3l18 18"/><path d="M10.6 10.6a2 2 0 002.8 2.8"/><path d="M9.9 5.2A11 11 0 0112 5c5 0 8.5 4.5 9.5 7-.4 1.1-1.2 2.3-2.4 3.4M6.2 6.2C3.9 7.7 2.8 10 2.5 12c.5 1.4 1.8 3.2 4.1 4.7A10.5 10.5 0 0012 19c1 0 2-.2 2.9-.5"/></svg><span>Hide Browser Bars</span></a>
        </div>
        <div class="workspace"><b>▣  $activeWorkspace branch</b><p>This branch opens on your EZ Browser home screen. Its browsing sessions stay separate.</p></div>
        <div class="foot">EZ BROWSER  ·  MADE FOR YOUR FLOW</div></body></html>
        """.trimIndent()
    }

    private fun navigate(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) return
        val url = when {
            q.startsWith("https://") || q.startsWith("http://") -> q
            q.contains(".") && !q.contains(" ") -> "https://$q"
            else -> {
                val base = when (searchEngine) {
                    "Bing" -> "https://www.bing.com/search?q="
                    "DuckDuckGo" -> "https://duckduckgo.com/?q="
                    "Brave" -> "https://search.brave.com/search?q="
                    else -> "https://www.google.com/search?q="
                }
                base + Uri.encode(q)
            }
        }
        tabHome[current] = false
        active()?.loadUrl(url)
        showActiveIfNeeded()
    }

    private val recentlyClosedTabs = mutableListOf<String>()
    private val MAX_TABS = 6

    private fun showTabs() {
        if (tabs.isEmpty()) return
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; setPadding(dp(16),dp(16),dp(16),dp(12))
            setBackgroundColor(background())
        }
        val header=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text="Your tabs  ·  ${tabs.size}/$MAX_TABS"; textSize=20f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg)
        },LinearLayout.LayoutParams(0,dp(46),1f))
        header.addView(TextView(this).apply {
            text="＋"; textSize=24f; gravity=Gravity.CENTER; setTextColor(accent); minWidth=dp(42)
            setOnClickListener { dialog.dismiss(); addTab("ezflexz://home") }
        })
        page.addView(header)
        page.addView(TextView(this).apply {
            text="Long-press ≡ to reorder · swipe a tab left to close"
            textSize=10f; setTextColor(muted); setPadding(dp(2),0,0,dp(12))
        })
        val list=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        fun renderRows() {
            list.removeAllViews()
            tabs.forEachIndexed { index, web ->
                val row=LinearLayout(this).apply {
                    orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
                    setPadding(dp(10),dp(8),dp(8),dp(8)); background=rounded(if(index==current) chipColor() else surfaceColor(),16f)
                    tag=index
                }
                val grip=TextView(this).apply {
                    text="≡"; textSize=22f; setTextColor(muted); gravity=Gravity.CENTER
                    minWidth=dp(38); contentDescription="Drag to reorder tab"
                    setOnLongClickListener {
                        val clip=android.content.ClipData.newPlainText("tab-index",index.toString())
                        if(Build.VERSION.SDK_INT>=24) startDragAndDrop(clip,View.DragShadowBuilder(this),index,0)
                        else {
                            @Suppress("DEPRECATION")
                            startDrag(clip,View.DragShadowBuilder(this),index,0)
                        }
                        true
                    }
                }
                row.addView(grip,LinearLayout.LayoutParams(dp(40),dp(48)))
                val title=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL }
                title.addView(TextView(this).apply {
                    text=(if(tabPrivate[index]) "PRIVATE  ·  " else "")+(web.title?.takeIf{it.isNotBlank()}?:web.url?:"New tab")
                    textSize=12f; setTextColor(fg); maxLines=1; ellipsize=android.text.TextUtils.TruncateAt.END
                })
                title.addView(TextView(this).apply {
                    text=if(branchGuard.isProtected("tab:"+tabGuardIds[index])) "Protected tab" else web.url?.let{Uri.parse(it).host}?: "Start page"
                    textSize=9f; setTextColor(muted); maxLines=1
                })
                row.addView(title,LinearLayout.LayoutParams(0,dp(48),1f))
                row.addView(TextView(this).apply {
                    text="•••"; textSize=17f; gravity=Gravity.CENTER; setTextColor(accent); minWidth=dp(42)
                    setOnClickListener {
                        val protected=branchGuard.isProtected("tab:"+tabGuardIds[index])
                        val actions=arrayOf("Switch to tab",if(protected)"Change tab password / PIN / fingerprint" else "Set tab password / PIN / fingerprint","Remove tab lock","Close tab")
                        AlertDialog.Builder(this@MainActivity).setTitle("Tab ${index+1}").setItems(actions){_,action->
                            when(action){0-> {dialog.dismiss();switchToTab(index)};1->{dialog.dismiss();configureTabProtection(index)};2->{dialog.dismiss();removeTabProtection(index)};3->{closeTabAt(index);if(tabs.isEmpty())dialog.dismiss() else renderRows()}}
                        }.setNegativeButton("Cancel",null).show()
                    }
                })
                row.setOnClickListener { dialog.dismiss(); switchToTab(index) }
                row.setOnDragListener { _,event ->
                    when(event.action) {
                        android.view.DragEvent.ACTION_DRAG_STARTED -> event.clipDescription?.hasMimeType("text/plain")==true
                        android.view.DragEvent.ACTION_DROP -> {
                            val from=event.localState as? Int ?: event.clipData.getItemAt(0).text.toString().toIntOrNull() ?: -1
                            moveTab(from,index); renderRows(); true
                        }
                        else -> true
                    }
                }
                var downX=0f
                row.setOnTouchListener { view,event ->
                    when(event.action) {
                        android.view.MotionEvent.ACTION_DOWN -> {downX=event.x;false}
                        android.view.MotionEvent.ACTION_UP -> {
                            val delta=event.x-downX
                            if(delta < -dp(70)) { closeTabAt(index); if(tabs.isEmpty())dialog.dismiss() else renderRows(); true } else false
                        }
                        else -> false
                    }
                }
                list.addView(row,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(7) })
            }
        }
        renderRows()
        val scroll=ScrollView(this).apply { addView(list) }
        page.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val footer=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        footer.addView(TextView(this).apply {
            text=if(recentlyClosedTabs.isEmpty()) "＋ New tab" else "↶ Restore closed"
            textSize=11f; setTextColor(accent); setPadding(dp(8),dp(12),dp(8),dp(8))
            setOnClickListener {
                dialog.dismiss()
                if(recentlyClosedTabs.isEmpty()) addTab("ezflexz://home")
                else addTab(recentlyClosedTabs.removeAt(recentlyClosedTabs.lastIndex))
            }
        },LinearLayout.LayoutParams(0,-2,1f))
        footer.addView(TextView(this).apply { text="DONE"; textSize=11f; setTextColor(muted); setPadding(dp(14),dp(12),dp(8),dp(8)); setOnClickListener{dialog.dismiss()} })
        page.addView(footer)
        dialog.setContentView(page)
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels*0.94f).toInt(),(resources.displayMetrics.heightPixels*0.78f).toInt())
    }

    private fun moveTab(from: Int, to: Int) {
        if(from !in tabs.indices || to !in tabs.indices || from==to) return
        fun <T> MutableList<T>.moveItem(source:Int,destination:Int) { val item=removeAt(source);add(destination.coerceIn(0,size),item) }
        tabs.moveItem(from,to);tabPrivate.moveItem(from,to);tabHome.moveItem(from,to);tabGuardIds.moveItem(from,to)
        current=when { current==from -> to; from<to && current in (from+1)..to -> current-1; to<from && current in to until from -> current+1; else -> current }
        if(splitFirst==from) splitFirst=to else if(from<splitFirst && splitFirst<=to) splitFirst-- else if(to<=splitFirst && splitFirst<from) splitFirst++
        if(splitSecond==from) splitSecond=to else if(from<splitSecond && splitSecond<=to) splitSecond-- else if(to<=splitSecond && splitSecond<from) splitSecond++
        showActive()
    }

    private fun switchToTab(index: Int) {
        if (index !in tabs.indices) return
        val scope = "tab:" + tabGuardIds[index]
        if (!branchGuard.isProtected(scope)) { current = index; showActive(); return }
        unlockProtectedScope(scope, "Unlock protected tab") {
            current = index
            showActive()
        }
    }

    private fun unlockProtectedScope(scope: String, title: String, onUnlocked: () -> Unit) {
        val policy = branchGuard.policy(scope)
        if (policy == null || !policy.enabled) { onUnlocked(); return }
        fun askCredential() {
            val dialog = android.app.Dialog(this)
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(22), dp(22), dp(22), dp(18))
                background = rounded(Color.parseColor("#151515"), 22f)
            }
            panel.addView(TextView(this).apply {
                text = title; textSize = 20f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(Color.WHITE)
            })
            panel.addView(TextView(this).apply {
                text = if (policy.passwordMode) "Enter your password to continue." else "Enter your " + policy.pinDigits + "-digit PIN to continue."
                textSize = 12f; setTextColor(Color.LTGRAY); setPadding(0, dp(7), 0, dp(14))
            })
            val credential = EditText(this).apply {
                hint = if (policy.passwordMode) "Password" else "PIN"
                inputType = if (policy.passwordMode) android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                    else android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
                setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
                background = rounded(Color.parseColor("#252525"), 14f)
                setPadding(dp(16), dp(13), dp(16), dp(13)); isSingleLine = true
            }
            panel.addView(credential, LinearLayout.LayoutParams(-1, dp(52)))
            val status = TextView(this).apply {
                textSize = 11f; setTextColor(Color.parseColor("#FF8A80"))
                setPadding(dp(2), dp(8), dp(2), 0); visibility = View.GONE
            }
            panel.addView(status)
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val cancel = TextView(this).apply {
                text = "CANCEL"; textSize = 11f; gravity = Gravity.CENTER
                setTextColor(Color.LTGRAY); setPadding(dp(12), dp(14), dp(12), dp(14))
                setOnClickListener { dialog.dismiss() }
            }
            val unlock = TextView(this).apply {
                text = "UNLOCK"; textSize = 11f; gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.BLACK)
                background = rounded(Color.WHITE, 12f); setPadding(dp(24), dp(14), dp(24), dp(14))
            }
            actions.addView(cancel, LinearLayout.LayoutParams(0, dp(48), 1f))
            actions.addView(unlock, LinearLayout.LayoutParams(0, dp(48), 1f))
            panel.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            panel.addView(TextView(this).apply {
                text = "USE RECOVERY CODE"
                textSize = 10f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                setTextColor(Color.WHITE); setPadding(dp(12), dp(16), dp(12), dp(8))
                setOnClickListener {
                    val recoveryInput = EditText(this@MainActivity).apply {
                        hint = "Enter one-time recovery code"
                        setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
                        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                        setSingleLine(true)
                    }
                    AlertDialog.Builder(this@MainActivity).setTitle("Recover protected space")
                        .setMessage("The recovery code can unlock this space once and will then be consumed.")
                        .setView(recoveryInput)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Verify", null)
                        .create().also { recoveryDialog ->
                            recoveryDialog.setOnShowListener {
                                recoveryDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                                    val code = recoveryInput.text.toString().trim()
                                    if (code.isBlank()) {
                                        recoveryInput.error = "Enter your recovery code"
                                        return@setOnClickListener
                                    }
                                    recoveryDialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                                    Thread {
                                        val result = runCatching { branchGuard.verifyRecovery(scope, code) }
                                            .getOrElse { BranchGuardStore.VerifyResult.NotConfigured }
                                        runOnUiThread {
                                            if (isFinishing || isDestroyed) return@runOnUiThread
                                            if (result is BranchGuardStore.VerifyResult.Success) {
                                                recoveryDialog.dismiss()
                                                dialog.dismiss()
                                                onUnlocked()
                                            } else {
                                                recoveryDialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                                                Toast.makeText(this@MainActivity,
                                                    if (result is BranchGuardStore.VerifyResult.LockedOut) "Recovery is temporarily locked. Try later." else "Recovery code is invalid or already used.",
                                                    Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }.start()
                                }
                            }
                            recoveryDialog.show()
                        }
                }
            }, LinearLayout.LayoutParams(-1, dp(40)))
            dialog.setContentView(panel)
            dialog.show()
            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
            dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.88f).toInt(), -2)
            unlock.setOnClickListener {
                val value = credential.text.toString()
                if (value.isBlank() || (!policy.passwordMode && value.length != policy.pinDigits)) {
                    status.text = if (policy.passwordMode) "Enter your password." else "Enter all " + policy.pinDigits + " digits."
                    status.visibility = View.VISIBLE
                    return@setOnClickListener
                }
                unlock.isEnabled = false
                unlock.text = "CHECKING…"
                status.visibility = View.GONE
                Thread {
                    val result = runCatching { branchGuard.verifyCredential(scope, value) }
                        .getOrElse { BranchGuardStore.VerifyResult.NotConfigured }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        when (result) {
                            is BranchGuardStore.VerifyResult.Success -> { dialog.dismiss(); onUnlocked() }
                            is BranchGuardStore.VerifyResult.LockedOut -> {
                                status.text = "Too many attempts. Try again later."
                                status.visibility = View.VISIBLE
                                unlock.isEnabled = false; unlock.text = "LOCKED"
                            }
                            is BranchGuardStore.VerifyResult.Failed -> {
                                status.text = "Incorrect password or PIN. Try again."
                                status.visibility = View.VISIBLE
                                unlock.isEnabled = true; unlock.text = "UNLOCK"
                                credential.requestFocus()
                            }
                            else -> {
                                status.text = "Lock details unavailable. Please try again."
                                status.visibility = View.VISIBLE
                                unlock.isEnabled = true; unlock.text = "UNLOCK"
                            }
                        }
                    }
                }.start()
            }
            credential.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) { unlock.performClick(); true } else false
            }
            credential.requestFocus()
        }
        if (!policy.biometric) { askCredential(); return }
        val manager = BiometricManager.from(this)
        if (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) != BiometricManager.BIOMETRIC_SUCCESS) {
            if (policy.requirePinAndBiometric) {
                Toast.makeText(this, "This lock requires a fingerprint. Enrol a supported biometric or change the lock policy.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Fingerprint is unavailable. Use your PIN.", Toast.LENGTH_SHORT).show()
                askCredential()
            }
            return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    if (branchGuard.verifyBiometric(scope) !is BranchGuardStore.VerifyResult.Success) {
                        Toast.makeText(this@MainActivity, "Biometric verification could not be completed.", Toast.LENGTH_SHORT).show()
                    } else if (policy.requirePinAndBiometric) {
                        askCredential()
                    } else {
                        onUnlocked()
                    }
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                        if (policy.requirePinAndBiometric) {
                            Toast.makeText(this@MainActivity, "Both fingerprint and the configured password or PIN are required for this lock.", Toast.LENGTH_LONG).show()
                        } else askCredential()
                    } else Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                }
                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    Toast.makeText(this@MainActivity, "Fingerprint not recognised. Try again.", Toast.LENGTH_SHORT).show()
                }
            })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(if (policy.requirePinAndBiometric) "Authenticate, then enter your password or PIN" else "Use your enrolled fingerprint")
            .setNegativeButtonText(if (policy.requirePinAndBiometric) "Cancel" else if (policy.passwordMode) "Use password instead" else "Use PIN instead")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(info)
    }

    private fun configureTabProtection(index: Int) {
        if (index !in tabs.indices) return
        val scope = "tab:" + tabGuardIds[index]
        fun configure() {
            configureProtection(scope, "Protect tab", "Tab protection saved") {
                if (index == current) { if (tabs.size > 1) switchToTab(if (index == 0) 1 else 0) else addTab("ezflexz://home") }
                showTabs()
            }
        }
        if (branchGuard.isProtected(scope)) unlockProtectedScope(scope, "Verify current tab lock", ::configure) else configure()
    }

    private fun configureProtection(scope: String, title: String, successMessage: String, afterSave: () -> Unit) {
        val choices = arrayOf(
            "Password",
            "4-digit PIN",
            "6-digit PIN",
            "Fingerprint with password fallback",
            "Fingerprint with PIN fallback",
            "Password + fingerprint (both required)",
            "PIN + fingerprint (both required)"
        )
        AlertDialog.Builder(this).setTitle(title).setItems(choices) { _, selected ->
            val passwordMode = selected == 0 || selected == 3 || selected == 5
            val digits = when (selected) { 1 -> 4; 2, 4, 6 -> 6; else -> 0 }
            val useBiometric = selected >= 3
            val requireBoth = selected == 5 || selected == 6
            if (useBiometric && BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) != BiometricManager.BIOMETRIC_SUCCESS) {
                Toast.makeText(this, "Set up a fingerprint in Android Settings first. Choose PIN protection for now.", Toast.LENGTH_LONG).show()
                return@setItems
            }
            val credential = EditText(this).apply {
                hint = if (passwordMode) "Create password (8–64 characters)" else "Create " + digits + "-digit PIN"
                inputType = if (passwordMode) android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                    else android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
                setTextColor(fg); setPadding(dp(20), dp(12), dp(20), dp(12))
            }
            val confirmCredential = EditText(this).apply {
                hint = if (passwordMode) "Confirm password" else "Confirm PIN"
                inputType = if (passwordMode) android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                    else android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
                setTextColor(fg); setPadding(dp(20), dp(12), dp(20), dp(12))
            }
            val fields = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(4), dp(20), dp(4))
                addView(credential, LinearLayout.LayoutParams(-1, -2))
                addView(confirmCredential, LinearLayout.LayoutParams(-1, -2))
            }
            val detail = when {
                requireBoth -> "Both fingerprint and your password or PIN are required every time."
                useBiometric -> "Fingerprint unlock is enabled. Your password or PIN remains available as a fallback."
                passwordMode -> "Use at least 8 characters, including a letter and a number."
                else -> "Your PIN is stored as a salted hash in the encrypted local vault."
            }
            AlertDialog.Builder(this).setTitle("Set protection").setMessage(detail).setView(fields)
                .setPositiveButton("Save") { _, _ ->
                    val value = credential.text.toString()
                    val validCredential = if (passwordMode) {
                        value.length in 8..64 && value.any { it.isLetter() } && value.any { it.isDigit() }
                    } else {
                        value.length == digits && value.all { it in '0'..'9' }
                    }
                    when {
                        !validCredential -> Toast.makeText(this,
                            if (passwordMode) "Use 8–64 characters with at least one letter and one number" else "Enter exactly " + digits + " digits",
                            Toast.LENGTH_LONG).show()
                        value != confirmCredential.text.toString() ->
                            Toast.makeText(this, "Entries do not match", Toast.LENGTH_SHORT).show()
                        else -> runCatching {
                            if (passwordMode) branchGuard.configurePassword(scope, value, useBiometric, requireBoth)
                            else branchGuard.configure(scope, value, digits, useBiometric, requireBoth)
                        }.onSuccess { recoveryCode ->
                            val recoveryView = LinearLayout(this).apply {
                                orientation = LinearLayout.VERTICAL
                                setPadding(dp(22), dp(8), dp(22), dp(4))
                                addView(TextView(this@MainActivity).apply {
                                    text = recoveryCode
                                    textSize = 16f; typeface = Typeface.MONOSPACE
                                    setTextColor(Color.WHITE); gravity = Gravity.CENTER
                                    setTextIsSelectable(true)
                                    setPadding(dp(12), dp(18), dp(12), dp(18))
                                    background = rounded(Color.parseColor("#252525"), 14f)
                                }, LinearLayout.LayoutParams(-1, -2))
                                addView(TextView(this@MainActivity).apply {
                                    text = "Save this one-time recovery code somewhere safe. It will be shown only once and can replace your PIN/password and biometric check if you lose access."
                                    textSize = 11f; setTextColor(Color.LTGRAY); setPadding(0, dp(12), 0, 0)
                                })
                            }
                            AlertDialog.Builder(this).setTitle("Save your recovery code")
                                .setView(recoveryView)
                                .setNeutralButton("Copy") { _, _ ->
                                    val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("EZ Browser recovery code", recoveryCode))
                                    Toast.makeText(this, "Recovery code copied", Toast.LENGTH_SHORT).show()
                                    afterSave()
                                }
                                .setPositiveButton("I've saved it") { _, _ ->
                                    Toast.makeText(this, successMessage, Toast.LENGTH_SHORT).show()
                                    afterSave()
                                }
                                .setCancelable(false)
                                .show()
                        }.onFailure { Toast.makeText(this, "Could not save protection", Toast.LENGTH_LONG).show() }
                    }
                }.setNegativeButton("Cancel", null).show()
        }.setNegativeButton("Cancel", null).show()
    }

    private fun removeTabProtection(index: Int) {
        if (index !in tabs.indices) return
        val scope = "tab:" + tabGuardIds[index]
        if (!branchGuard.isProtected(scope)) {
            Toast.makeText(this, "This tab is not protected", Toast.LENGTH_SHORT).show(); return
        }
        unlockProtectedScope(scope, "Verify tab lock before removal") {
            if (branchGuard.disableAfterPolicyVerified(scope)) {
                Toast.makeText(this, "Tab protection removed", Toast.LENGTH_SHORT).show(); showTabs()
            }
        }
    }

    private fun closeTabAt(index: Int) {
        if (index !in tabs.indices) return
        val web = tabs[index]
        if (!tabPrivate[index]) web.url?.takeIf { it.startsWith("http") }?.let {
            recentlyClosedTabs.add(it)
            if (recentlyClosedTabs.size > 10) recentlyClosedTabs.removeAt(0)
        }
        (web.parent as? ViewGroup)?.removeView(web); destroyBrowserWebView(web)
        tabs.removeAt(index); tabPrivate.removeAt(index); tabHome.removeAt(index); tabGuardIds.removeAt(index)
        if (tabs.isEmpty()) addTab("ezflexz://home") else {
            current = when { current > index -> current - 1; current == index -> (index - 1).coerceAtLeast(0); else -> current }
            showActive(); updateTabCount()
        }
        persistProfileTabs()
    }

    private fun closeCurrentTab() { closeTabAt(current) }


    private fun downloadsDialog() {
        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val cursor = manager.query(DownloadManager.Query())
        val ids = mutableListOf<Long>()
        val rows = mutableListOf<String>()
        cursor?.use { cur ->
            val idCol = cur.getColumnIndex(DownloadManager.COLUMN_ID)
            val titleCol = cur.getColumnIndex(DownloadManager.COLUMN_TITLE)
            val statusCol = cur.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val totalCol = cur.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val doneCol = cur.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            while (cur.moveToNext()) {
                val id = cur.getLong(idCol)
                val title = if (titleCol >= 0) cur.getString(titleCol) ?: "Download" else "Download"
                val status = if (statusCol >= 0) cur.getInt(statusCol) else -1
                val total = if (totalCol >= 0) cur.getLong(totalCol) else -1L
                val done = if (doneCol >= 0) cur.getLong(doneCol) else 0L
                val state = when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> "Completed"
                    DownloadManager.STATUS_FAILED -> "Failed"
                    DownloadManager.STATUS_PAUSED -> "Paused"
                    DownloadManager.STATUS_PENDING -> "Waiting"
                    DownloadManager.STATUS_RUNNING -> if (total > 0) "Downloading · " + ((done * 100) / total).coerceIn(0, 100) + "%" else "Downloading"
                    else -> "Unknown"
                }
                ids.add(id)
                rows.add(title + " — " + state)
            }
        }
        if (ids.isEmpty()) {
            AlertDialog.Builder(this).setTitle("EZ Downloads")
                .setMessage("No downloads yet. Files downloaded from websites will appear here.")
                .setPositiveButton("OK", null).show()
            return
        }
        AlertDialog.Builder(this).setTitle("EZ Downloads · " + ids.size)
            .setItems(rows.toTypedArray()) { _, index ->
                val id = ids[index]
                AlertDialog.Builder(this).setTitle(rows[index])
                    .setItems(arrayOf("Open system downloads", "Remove from list")) { _, action ->
                        if (action == 0) {
                            try { startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
                            catch (_: Exception) { Toast.makeText(this, "Open Downloads from your device", Toast.LENGTH_SHORT).show() }
                        } else {
                            manager.remove(id)
                            downloadsDialog()
                        }
                    }.setNegativeButton("Close", null).show()
            }.setPositiveButton("Refresh", null)
            .setNeutralButton("System downloads") { _, _ ->
                try { startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) } catch (_: Exception) { }
            }.show()
    }

    private fun bookmark() {
        val url = active()?.url?.takeIf { it.startsWith("http") } ?: return
        val b = prefs.getStringSet("bookmarks", emptySet())?.toMutableSet() ?: mutableSetOf()
        b.add(url); prefs.edit().putStringSet("bookmarks", b).apply()
        Toast.makeText(this, "Saved to bookmarks", Toast.LENGTH_SHORT).show()
    }

    private fun pinCurrentPage() {
        val url = active()?.url?.takeIf { it.startsWith("http") } ?: return
        val title = active()?.title?.takeIf { it.isNotBlank() }?.take(24) ?: Uri.parse(url).host ?: "Website"
        val saved = (prefs.getStringSet("quick_access", emptySet()) ?: emptySet()).toMutableSet()
        saved.removeAll { it.substringAfter("|", "") == url }
        saved.add("$title|$url")
        prefs.edit().putStringSet("quick_access", saved).apply()
        Toast.makeText(this, "Pinned to Home", Toast.LENGTH_SHORT).show()
    }

    private fun applyDesktopSettings(web: WebView, enabled: Boolean) {
        val settings = web.settings
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = enabled
        settings.displayZoomControls = false
        // A real desktop UA; replacing "Mobile" in the Android UA leaves sites
        // detecting Android and continuing to serve their mobile experience.
        settings.userAgentString = if (enabled)
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        else WebSettings.getDefaultUserAgent(this)
        web.setInitialScale(0)
        settings.textZoom = 100
    }

    private fun applyDesktopViewport(web: WebView) {
        val script = "(function(){var m=document.querySelector('meta[name=viewport]');if(!m){m=document.createElement('meta');m.name='viewport';document.head.appendChild(m);}m.setAttribute('content','width=1280, initial-scale=1, maximum-scale=3, user-scalable=yes');document.documentElement.style.minWidth='1024px';document.body.style.minWidth='1024px';window.dispatchEvent(new Event('resize'));})();"
        web.evaluateJavascript(script, null)
    }

    private fun setDesktopMode(enabled: Boolean) {
        isDesktop = enabled
        prefs.edit().putBoolean("desktop", enabled).apply()
        tabs.forEachIndexed { index, web ->
            applyDesktopSettings(web, enabled)
            if (tabHome.getOrNull(index) != true) web.reload()
        }
        setChromeVisible(true)
        Toast.makeText(this, if (enabled) "Desktop site enabled — page reloading" else "Mobile site enabled — page reloading", Toast.LENGTH_SHORT).show()
    }

    private val navigationAutoHideHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private val navigationAutoHideTask=Runnable {
        if(::bottom.isInitialized && bottom.visibility==View.VISIBLE) {
            bottom.animate().alpha(0f).translationY(dp(20).toFloat()).setDuration(260).withEndAction {
                bottom.visibility=View.GONE
                if(::navRevealZone.isInitialized) { navRevealZone.isClickable = true; navRevealZone.visibility = View.VISIBLE }
            }.start()
        }
    }
    private fun revealNavigationBar(){
        if(!::bottom.isInitialized)return
        navigationAutoHideHandler.removeCallbacks(navigationAutoHideTask);bottom.animate().cancel()
        bottom.visibility=View.VISIBLE;bottom.alpha=0f;bottom.translationY=dp(18).toFloat()
        if(::navRevealZone.isInitialized) { navRevealZone.isClickable = false; navRevealZone.visibility = View.GONE }
        bottom.animate().alpha(1f).translationY(0f).setDuration(200).start()
        scheduleNavigationAutoHide()
    }
    private fun scheduleNavigationAutoHide(){
        navigationAutoHideHandler.removeCallbacks(navigationAutoHideTask)
        navigationAutoHideHandler.postDelayed(navigationAutoHideTask,20000L)
    }

    private fun setChromeVisible(visible: Boolean, userInitiated: Boolean = false) {
        // A manually hidden browser chrome stays hidden through scroll, taps,
        // tab changes and gestures. Only an explicit user control can restore it.
        if (userInitiated) {
            chromeManuallyHidden = !visible
            prefs.edit().putBoolean("chrome_manually_hidden", chromeManuallyHidden).apply()
        } else if (visible && chromeManuallyHidden) {
            return
        }
        if (!::top.isInitialized || !::bottom.isInitialized || chromeVisible == visible) return
        chromeVisible = visible
        if (::chromeReveal.isInitialized) chromeReveal.visibility = if (visible) View.GONE else View.VISIBLE
        top.animate().cancel()
        bottom.animate().cancel()
        if (visible) {
            // GONE (not INVISIBLE) removes the chrome from the vertical layout.
            // Reset translations before revealing to avoid a blank top/bottom gap.
            top.translationY = 0f
            bottom.translationY = 0f
            top.alpha = 1f
            bottom.alpha = 1f
            top.visibility = View.VISIBLE
            bottom.visibility = View.VISIBLE
        } else {
            top.animate().alpha(0f).setDuration(140).withEndAction {
                if (!chromeVisible) {
                    top.visibility = View.GONE
                    top.alpha = 1f
                }
            }.start()
            bottom.animate().alpha(0f).setDuration(140).withEndAction {
                if (!chromeVisible) {
                    bottom.visibility = View.GONE
                    bottom.alpha = 1f
                }
            }.start()
        }
    }

    private fun menu() {
        val dialog = android.app.Dialog(this)
        val panel = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(18),dp(18),dp(18),dp(14)); background=rounded(Color.parseColor("#171717"),28f) }
        val header=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        header.addView(ImageView(this).apply { setImageResource(R.drawable.ic_launcher_foreground); contentDescription="EZ Browser" },LinearLayout.LayoutParams(dp(38),dp(38)))
        val brand=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(10),0,0,0) }
        brand.addView(TextView(this).apply { text="EZ Browser"; textSize=18f; typeface=Typeface.create("sans-serif-medium",0); setTextColor(Color.WHITE) })
        brand.addView(TextView(this).apply { text="BROWSER CONTROLS"; textSize=9f; letterSpacing=1.2f; setTextColor(Color.GRAY) })
        header.addView(brand,LinearLayout.LayoutParams(0,-2,1f))
        header.addView(TextView(this).apply { text="×"; textSize=26f; gravity=Gravity.CENTER; setTextColor(Color.LTGRAY); setOnClickListener{dialog.dismiss()} },LinearLayout.LayoutParams(dp(40),dp(42)))
        panel.addView(header)
        panel.addView(TextView(this).apply { text=active()?.title?.takeIf{it.isNotBlank()} ?: active()?.url ?: "Ready for your next page"; textSize=11f; setTextColor(Color.LTGRAY); maxLines=2; setPadding(0,dp(12),0,dp(14)) })
        fun section(label:String){ panel.addView(TextView(this).apply{text=label;textSize=9f;letterSpacing=1.3f;typeface=Typeface.create("sans-serif-medium",0);setTextColor(Color.GRAY);setPadding(dp(3),dp(12),0,dp(8))}) }
        fun item(label:String,detail:String,icon:Int,action:()->Unit){
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(10),dp(10),dp(10),dp(10));background=rounded(Color.parseColor("#242424"),16f);isClickable=true;isFocusable=true;setOnClickListener{dialog.dismiss();action()}}
            row.addView(FrameLayout(this).apply{background=rounded(Color.parseColor("#303030"),12f);addView(ImageView(this@MainActivity).apply{setImageResource(icon);imageTintList=android.content.res.ColorStateList.valueOf(Color.LTGRAY)},FrameLayout.LayoutParams(dp(19),dp(19),Gravity.CENTER))},LinearLayout.LayoutParams(dp(38),dp(38)).apply{marginEnd=dp(12)})
            val labels=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
            labels.addView(TextView(this).apply{text=label;textSize=13f;setTextColor(Color.WHITE);typeface=Typeface.create("sans-serif-medium",0)})
            labels.addView(TextView(this).apply{text=detail;textSize=10f;setTextColor(Color.LTGRAY)})
            row.addView(labels,LinearLayout.LayoutParams(0,-2,1f));panel.addView(row,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(7)})
        }
        section("BROWSER")
        item("New tab","Open a fresh page",R.drawable.ic_add){addTab("ezflexz://home")}
        item("Private tab","Browse without saving history",R.drawable.ic_shield){addTab(homePage,true)}
        item("Tabs","${tabs.size} open · manage and lock tabs",R.drawable.ic_tabs){showTabs()}
        item("Branches","Switch workspace and branch locks",R.drawable.ic_branch){workspaceDialog()}
        section("PAGE TOOLS")
        item("Find in page","Search this website",R.drawable.ic_search){findOnPage()}
        item("Reader mode","Extract the page text into a clean reading view",R.drawable.ic_visibility){readerMode()}
        item("Translate page","Open this page in Google Translate",R.drawable.ic_search){translateCurrentPage()}
        item("Voice search","Speak a search query",R.drawable.ic_search){startVoiceSearch()}
        item("Share page","Send the current page",R.drawable.ic_share){active()?.url?.let{startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,it),"Share page"))}}
        item("Desktop site",if(isDesktop)"Currently enabled" else "Currently disabled",R.drawable.ic_visibility){setDesktopMode(!isDesktop)}
        section("PREFERENCES")
        item("Privacy & data","Manage browsing data",R.drawable.ic_shield){privacyDialog()}
        item("Settings","Appearance and browser controls",R.drawable.ic_settings){settingsDialog()}
        item("Hide browser bars","Clear the browser view",R.drawable.ic_visibility_off){setChromeVisible(false,userInitiated=true)}
        section("YOUR LIBRARY")
        item("Bookmarks","Your saved websites",R.drawable.ic_tabs){showSaved("bookmarks","Bookmarks")}
        item("History","Recently visited pages",R.drawable.ic_tabs){showSaved("history","History")}
        item("Downloads","Downloaded files and activity",R.drawable.ic_tabs){downloadsDialog()}
        item("Quick notes","Notes stored on this device",R.drawable.ic_settings){
            val note=EditText(this).apply{setText(prefs.getString("quick_note","") ?: "");hint="Write a note";setTextColor(textColor());minLines=4;gravity=Gravity.TOP}
            AlertDialog.Builder(this).setTitle("Quick notes").setView(note).setPositiveButton("Save"){_,_->prefs.edit().putString("quick_note",note.text.toString()).apply()}.setNegativeButton("Cancel",null).show()
        }
        val scroll=ScrollView(this).apply{isFillViewport=true;clipToPadding=false;addView(panel)}
        dialog.setContentView(scroll);dialog.show()
        dialog.window?.apply{setBackgroundDrawableResource(android.R.color.transparent);setLayout((resources.displayMetrics.widthPixels*.90f).toInt(),(resources.displayMetrics.heightPixels*.88f).toInt());setGravity(Gravity.CENTER);setDimAmount(.48f);addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)}
        panel.alpha=0f;panel.translationY=dp(16).toFloat();panel.animate().alpha(1f).translationY(0f).setDuration(190).start()
    }

    private fun sidePanelDialog() {
        val dialog=android.app.Dialog(this)
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(18),dp(18),dp(18));background=rounded(Color.parseColor("#171717"),26f)}
        val header=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        val heading=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        heading.addView(TextView(this).apply{text="Your library";textSize=20f;typeface=Typeface.create("sans-serif-medium",0);setTextColor(Color.WHITE)})
        heading.addView(TextView(this).apply{text="SAVED AND RECENT";textSize=9f;letterSpacing=1.2f;setTextColor(Color.GRAY)})
        header.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
        header.addView(TextView(this).apply{text="×";textSize=26f;gravity=Gravity.CENTER;setTextColor(Color.LTGRAY);setOnClickListener{dialog.dismiss()}},LinearLayout.LayoutParams(dp(40),dp(42)))
        panel.addView(header)
        panel.addView(TextView(this).apply{text=active()?.title?.takeIf{it.isNotBlank()} ?: active()?.url ?: "Your saved pages in one place";textSize=11f;setTextColor(Color.LTGRAY);maxLines=2;setPadding(0,dp(10),0,dp(16))})
        fun entry(icon:String,name:String,detail:String,action:()->Unit){
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(12),dp(13),dp(10),dp(13));background=rounded(Color.parseColor("#242424"),16f);isClickable=true;isFocusable=true;setOnClickListener{dialog.dismiss();action()}}
            row.addView(TextView(this).apply{text=icon;textSize=21f;gravity=Gravity.CENTER;setTextColor(Color.LTGRAY)},LinearLayout.LayoutParams(dp(42),dp(42)))
            val labels=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(8),0,0,0)}
            labels.addView(TextView(this).apply{text=name;textSize=14f;typeface=Typeface.create("sans-serif-medium",0);setTextColor(Color.WHITE)})
            labels.addView(TextView(this).apply{text=detail;textSize=10f;setTextColor(Color.LTGRAY)})
            row.addView(labels,LinearLayout.LayoutParams(0,-2,1f));row.addView(TextView(this).apply{text="›";textSize=22f;setTextColor(Color.GRAY)})
            panel.addView(row,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(9)})
        }
        entry("▣","Bookmarks","Your saved websites"){showSaved("bookmarks","Bookmarks")}
        entry("◷","History","Recently visited pages"){showSaved("history","History")}
        entry("⇩","Downloads","Files and download activity"){downloadsDialog()}
        panel.addView(TextView(this).apply{text="QUICK NOTES";textSize=9f;letterSpacing=1.2f;setTextColor(Color.GRAY);setPadding(dp(3),dp(15),0,dp(8))})
        entry("✎","Quick notes","Notes stored on this device"){
            val note=EditText(this).apply{setText(prefs.getString("quick_note","") ?: "");hint="Write a note";setTextColor(textColor());minLines=4;gravity=Gravity.TOP}
            AlertDialog.Builder(this).setTitle("Quick notes").setView(note).setPositiveButton("Save"){_,_->prefs.edit().putString("quick_note",note.text.toString()).apply()}.setNegativeButton("Cancel",null).show()
        }
        val scroll=ScrollView(this).apply{isFillViewport=true;clipToPadding=false;addView(panel)}
        dialog.setContentView(scroll);dialog.show()
        dialog.window?.apply{setBackgroundDrawableResource(android.R.color.transparent);setLayout((resources.displayMetrics.widthPixels*.88f).toInt(),(resources.displayMetrics.heightPixels*.84f).toInt());setGravity(Gravity.END or Gravity.CENTER_VERTICAL);setDimAmount(.42f);addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)}
        panel.translationX=dp(22).toFloat();panel.alpha=0f;panel.animate().translationX(0f).alpha(1f).setDuration(200).start()
    }

    private fun configureSplitView() {
        if (tabs.size < 2) {
            Toast.makeText(this, "Open at least two tabs to use split screen", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = tabs.mapIndexed { i, web -> "${i + 1}. ${web.title?.takeIf { it.isNotBlank() } ?: web.url ?: "New tab"}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Choose second page").setItems(labels) { _, selected ->
            if (selected == current) {
                Toast.makeText(this, "Choose a different tab", Toast.LENGTH_SHORT).show()
            } else {
                splitFirst = current
                splitSecond = selected
                splitMode = true
                showActive()
            }
        }.setNegativeButton("Cancel", null).show()
    }

    private fun findOnPage() {
        val input = EditText(this).apply { hint = "Find text on this page"; setTextColor(textColor()) }
        AlertDialog.Builder(this).setTitle("Find in page").setView(input).setPositiveButton("Find") { _, _ ->
            active()?.findAllAsync(input.text.toString())
        }.setNegativeButton("Close", null).show()
    }

    private fun startVoiceSearch() {
        val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Speak what you want to search")
        }
        try { startActivityForResult(intent, voiceSearchRequestCode) }
        catch (_: Exception) { Toast.makeText(this, "No voice recognition service is available", Toast.LENGTH_LONG).show() }
    }

    private fun translateCurrentPage() {
        val url = active()?.url
        if (url.isNullOrBlank() || !(url.startsWith("https://") || url.startsWith("http://"))) {
            Toast.makeText(this, "Open a website first", Toast.LENGTH_SHORT).show()
            return
        }
        addTab("https://translate.google.com/translate?sl=auto&tl=en&u=" + Uri.encode(url))
    }

    private fun readerMode() {
        val web = active() ?: return
        val url = web.url
        if (url.isNullOrBlank() || !(url.startsWith("https://") || url.startsWith("http://"))) {
            Toast.makeText(this, "Open an article or webpage first", Toast.LENGTH_SHORT).show()
            return
        }
        val script = """(function(){var e=document.querySelector('article')||document.querySelector('main')||document.body;return JSON.stringify({title:document.title||'Reader mode',text:(e.innerText||e.textContent||'').trim()});})()"""
        web.evaluateJavascript(script) { raw ->
            val payload = runCatching { org.json.JSONTokener(raw ?: "null").nextValue() as? String }.getOrNull()
            val data = runCatching { org.json.JSONObject(payload ?: "") }.getOrNull()
            val title = data?.optString("title", "Reader mode") ?: "Reader mode"
            val body = data?.optString("text", "")?.take(180000) ?: ""
            if (body.isBlank()) {
                Toast.makeText(this, "This page did not expose readable text", Toast.LENGTH_SHORT).show()
                return@evaluateJavascript
            }
            val safeTitle = android.text.Html.escapeHtml(title)
            val safeBody = android.text.Html.escapeHtml(body)
            val html = "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'><title>$safeTitle</title><style>body{max-width:720px;margin:36px auto;padding:0 22px;background:#101010;color:#eee;font:18px/1.75 Georgia,serif}h1{font:bold 28px/1.25 Arial,sans-serif;margin-bottom:28px}p{white-space:pre-wrap}</style></head><body><h1>$safeTitle</h1><p>$safeBody</p></body></html>"
            web.loadDataWithBaseURL(url, html, "text/html", "UTF-8", url)
            Toast.makeText(this, "Reader view opened. Use Back to return.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showSaved(key: String, title: String) {
        val values = (prefs.getStringSet(key, emptySet()) ?: emptySet()).toList().reversed()
        if (values.isEmpty()) { Toast.makeText(this, "Nothing saved yet", Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(this).setTitle(title).setItems(values.toTypedArray()) { _, i -> addTab(values[i]) }
            .setNeutralButton("Clear list") { _, _ -> prefs.edit().remove(key).apply(); Toast.makeText(this, "$title cleared", Toast.LENGTH_SHORT).show() }
            .setNegativeButton("Close", null).show()
    }

    private fun profileId(name: String): String = "ezflexz_" + (if (activeProfileId == "personal") "" else activeProfileId + "_") +
        name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(32)

    private fun scopedBranch(name: String): String = "profile:" + activeProfileId + ":branch:" + name

    private fun workspaceNames(): MutableSet<String> =
        (prefs.getStringSet("workspaces", setOf("Personal", "Work")) ?: setOf("Personal", "Work")).toMutableSet().apply {
            remove("Default")
            add("Personal")
            add("Work")
            prefs.edit().putStringSet("workspaces", this).apply()
        }

    private val PROFILE_AVATARS = arrayOf("🙂", "🧑", "👩", "👨", "🧑‍💻", "👩‍💻", "👨‍💻", "🎓", "💼", "🎨", "🚀", "⭐")

    private fun profileDialog() {
        val profiles = profileStore.all()
        val labels = profiles.map { "${it.avatar}  ${it.name}" + if (it.id == activeProfileId) "  ·  Current" else "" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Who is browsing?")
            .setItems(labels) { _, index ->
                val selected = profiles[index]
                AlertDialog.Builder(this).setTitle("${selected.avatar}  ${selected.name}")
                    .setItems(arrayOf("Switch to profile", "Edit name, avatar and bio", "Manage branches")) { _, action ->
                        when (action) {
                            0 -> switchProfile(selected.id)
                            1 -> editProfileDialog(selected.id)
                            2 -> if (selected.id == activeProfileId) workspaceDialog() else switchProfile(selected.id) { workspaceDialog() }
                        }
                    }.setNegativeButton("Cancel", null).show()
            }.setNeutralButton("＋ Add profile") { _, _ -> createProfileDialog() }
            .setNegativeButton("Close", null).show()
    }

    private fun createProfileDialog() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            AlertDialog.Builder(this).setTitle("Profile isolation unavailable")
                .setMessage("Update Android System WebView or Chrome to a version that supports multiple profiles. EZ Browser will not create profiles that silently share website logins.")
                .setPositiveButton("OK", null).show()
            return
        }
        val name = EditText(this).apply { hint="Profile name"; setTextColor(fg); setSingleLine(true) }
        val bio = EditText(this).apply { hint="Short bio (optional)"; setTextColor(fg); setSingleLine(true) }
        val avatar = Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, PROFILE_AVATARS) }
        val form = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(20),dp(8),dp(20),dp(4)); addView(name); addView(avatar); addView(bio) }
        val dialog = AlertDialog.Builder(this).setTitle("Create browser profile")
            .setMessage("Each profile gets its own website session, tabs and browser preferences.")
            .setView(form).setPositiveButton("Create", null).setNegativeButton("Cancel", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val clean = name.text.toString().trim()
                if (clean.isBlank() || profileStore.all().any { it.name.equals(clean,true) }) {
                    Toast.makeText(this, "Enter a unique profile name", Toast.LENGTH_SHORT).show()
                } else {
                    val profile = profileStore.create(clean, avatar.selectedItem.toString(), bio.text.toString())
                    dialog.dismiss(); switchProfile(profile.id)
                }
            }
        }
        dialog.show()
    }

    private fun editProfileDialog(id: String) {
        val profile = profileStore.get(id)
        val name = EditText(this).apply { setText(profile.name); setTextColor(fg); setSingleLine(true) }
        val bio = EditText(this).apply { setText(profile.bio); setTextColor(fg); hint="Short bio"; setSingleLine(true) }
        val avatar = Spinner(this).apply {
            adapter=ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, PROFILE_AVATARS)
            setSelection(PROFILE_AVATARS.indexOf(profile.avatar).coerceAtLeast(0))
        }
        val form = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(20),dp(8),dp(20),dp(4)); addView(name); addView(avatar); addView(bio) }
        AlertDialog.Builder(this).setTitle("Edit profile").setView(form)
            .setPositiveButton("Save") { _, _ ->
                val clean=name.text.toString().trim()
                if (clean.isBlank() || profileStore.all().any { it.id != id && it.name.equals(clean,true) }) {
                    Toast.makeText(this, "Choose a unique profile name", Toast.LENGTH_SHORT).show()
                } else { profileStore.update(id,clean,avatar.selectedItem.toString(),bio.text.toString()); if(id==activeProfileId) showActive() }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun switchProfile(id: String, afterSwitch: (() -> Unit)? = null) {
        if (id == activeProfileId) { afterSwitch?.invoke(); return }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            Toast.makeText(this, "Separate browser profiles are not supported by this WebView", Toast.LENGTH_LONG).show()
            return
        }
        persistProfileTabs()
        host.removeAllViews()
        tabs.forEach { runCatching { it.onPause() } }
        profileTabStates[activeProfileId] = ProfileTabs(tabs.toList(),tabPrivate.toList(),tabHome.toList(),tabGuardIds.toList(),current)
        tabs.clear(); tabPrivate.clear(); tabHome.clear(); tabGuardIds.clear()
        activeProfileId=id; profileStore.setActive(id)
        prefs=getSharedPreferences("ezflexz_browser_profile_$id",Context.MODE_PRIVATE)
        chromeManuallyHidden=prefs.getBoolean("chrome_manually_hidden",false)
        isDark=prefs.getBoolean("dark",true)
        accent=themePalette().accent
        isDesktop=prefs.getBoolean("desktop",false)
        searchEngine=prefs.getString("engine","Google")?:"Google"
        homePage=prefs.getString("home","https://www.google.com")?:"https://www.google.com"
        activeWorkspace=prefs.getString("workspace_active","Personal")?:"Personal"
        profileTabStates.remove(id)?.let { state ->
            tabs.addAll(state.tabs); tabPrivate.addAll(state.privateTabs); tabHome.addAll(state.homeTabs); tabGuardIds.addAll(state.guardIds)
            current=state.current.coerceIn(0,(tabs.size-1).coerceAtLeast(0))
            tabs.forEach { runCatching { it.onResume() } }
        } ?: run { current=0 }
        splitMode=false
        if(tabs.isEmpty()) addTab("ezflexz://home") else showActive()
        setChromeVisible(!chromeManuallyHidden,userInitiated=false)
        afterSwitch?.invoke()
    }

    private fun workspaceDialog() {
        val profileIsolationAvailable = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "Branches"; textSize = 26f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        header.addView(TextView(this).apply {
            text = "×"; textSize = 28f; setTextColor(muted); gravity = Gravity.CENTER
            setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(dp(42), dp(48)))
        page.addView(header)
        page.addView(TextView(this).apply {
            text = "Choose a workspace or manage its details, lock and settings from one place."
            textSize = 12f; setTextColor(muted); setPadding(0, 0, 0, dp(18))
        })
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun render() {
            list.removeAllViews()
            val names = workspaceNames().toList().sortedWith(compareBy<String> { it != "Personal" }.thenBy { it.lowercase() })
            names.forEach { name ->
                val selected = name == activeWorkspace
                val protected = branchGuard.isProtected(scopedBranch(name))
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    background = rounded(if (selected) Color.parseColor("#292929") else Color.parseColor("#171717"), 22f)
                }
                val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                titleRow.addView(TextView(this).apply {
                    text = (if (protected) "🔒  " else "") + name
                    textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
                }, LinearLayout.LayoutParams(0, dp(34), 1f))
                titleRow.addView(TextView(this).apply {
                    text = if (selected) "ACTIVE" else "BRANCH"
                    textSize = 9f; typeface = Typeface.DEFAULT_BOLD; setTextColor(if (selected) Color.WHITE else muted)
                    setPadding(dp(9), dp(6), dp(9), dp(6)); background = rounded(Color.parseColor("#333333"), 999f)
                })
                card.addView(titleRow)
                card.addView(TextView(this).apply {
                    text = if (selected) "Currently selected workspace" else "Separate browsing workspace"
                    textSize = 10f; setTextColor(muted); setPadding(0, 0, 0, dp(12))
                })
                val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val select = TextView(this).apply {
                    text = if (selected) "SELECTED" else "SELECT"
                    gravity = Gravity.CENTER; textSize = 10f; typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE); background = rounded(Color.parseColor("#303030"), 999f)
                    setPadding(dp(16), dp(11), dp(16), dp(11))
                    isEnabled = !selected
                    alpha = if (selected) .55f else 1f
                    setOnClickListener {
                        if (!profileIsolationAvailable && !name.equals("Personal", true)) showProfileIsolationMessage()
                        else { dialog.dismiss(); switchWorkspace(name) }
                    }
                }
                actions.addView(select, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(8) })
                val edit = TextView(this).apply {
                    text = "EDIT  ·  LOCK  ·  DETAILS"; gravity = Gravity.CENTER
                    textSize = 9f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
                    background = rounded(Color.parseColor("#242424"), 999f)
                    setPadding(dp(12), dp(11), dp(12), dp(11))
                    setOnClickListener { editWorkspacePage(name, dialog) }
                }
                actions.addView(edit, LinearLayout.LayoutParams(0, dp(42), 1f))
                card.addView(actions)
                list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
            }
            val add = TextView(this).apply {
                text = "+  CREATE NEW BRANCH"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER; setTextColor(Color.WHITE); background = rounded(Color.parseColor("#202020"), 999f)
                setPadding(dp(16), dp(16), dp(16), dp(16))
                setOnClickListener { dialog.dismiss(); createWorkspaceDialog() }
            }
            list.addView(add, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
            if (!profileIsolationAvailable) list.addView(TextView(this).apply {
                text = "This WebView does not support isolated branch sessions. Branch switching is disabled to prevent shared website logins."
                textSize = 10f; setTextColor(muted); setPadding(dp(4), dp(12), dp(4), 0)
            })
        }
        render()
        scroll.addView(list)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(page)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(-1, -1)
            setGravity(Gravity.CENTER)
        }
    }

    private fun editWorkspacePage(name: String, parent: android.app.Dialog) {
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK)
            setPadding(dp(20), dp(18), dp(20), dp(20))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = name; textSize = 24f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, dp(52), 1f))
        header.addView(TextView(this).apply {
            text = "DONE"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            setOnClickListener { dialog.dismiss(); parent.dismiss(); workspaceDialog() }
        })
        page.addView(header)
        page.addView(TextView(this).apply {
            text = "Manage this branch in one dedicated space."
            textSize = 11f; setTextColor(muted); setPadding(0, 0, 0, dp(18))
        })
        fun action(title: String, detail: String, run: () -> Unit) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = rounded(Color.parseColor("#181818"), 18f)
                setPadding(dp(16), dp(15), dp(16), dp(15)); isClickable = true; isFocusable = true
                setOnClickListener { run() }
            }
            card.addView(TextView(this).apply { text = title; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
            card.addView(TextView(this).apply { text = detail; textSize = 10f; setTextColor(muted); setPadding(0, dp(4), 0, 0) })
            page.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        }
        action("Branch details & resources", "Rename, manage links, notes and workspace content") {
            dialog.dismiss(); parent.dismiss(); openWorkspaceDashboard(name)
        }
        action(if (branchGuard.isProtected(scopedBranch(name))) "Change branch lock" else "Set branch lock",
            "Configure PIN, password or fingerprint protection") {
            dialog.dismiss(); configureBranchProtection(name)
        }
        action("Remove branch lock", "Verify your current lock before removing protection") {
            dialog.dismiss(); removeBranchProtection(name)
        }
        if (!name.equals("Personal", true)) action("Delete branch", "Remove this branch and its workspace data") {
            AlertDialog.Builder(this).setTitle("Delete $name?")
                .setMessage("This removes the branch and its saved workspace resources.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete") { _, _ ->
                    val all = workspaceNames().toMutableSet()
                    all.remove(name)
                    prefs.edit().putStringSet("workspaces", all).apply()
                    if (activeWorkspace == name) {
                        activeWorkspace = "Personal"
                        prefs.edit().putString("workspace_active", activeWorkspace).apply()
                    }
                    dialog.dismiss(); parent.dismiss(); workspaceDialog()
                }.show()
        }
        dialog.setContentView(page)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(-1, -1)
            setGravity(Gravity.CENTER)
        }
    }

    private fun showProfileIsolationMessage() {
        AlertDialog.Builder(this).setTitle("Separate branch sessions unavailable")
            .setMessage("This Android System WebView does not support multi-profile sessions. Update Android System WebView or Chrome to enable separate website logins. Branch lock settings remain available.")
            .setPositiveButton("OK", null).show()
    }

    private fun activateWorkspace(name: String, afterSwitch: () -> Unit = {}) {
        if (!name.equals("Personal", true) && !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            showProfileIsolationMessage()
            return
        }
        fun openBranch() {
            if (!activeWorkspace.equals(name, true)) {
                persistProfileTabs()
                discardCurrentBranchWebViews()
                activeWorkspace = name
                prefs.edit().putString("workspace_active", name).apply()
                restoreProfileTabs()
                setChromeVisible(!chromeManuallyHidden, userInitiated = false)
            }
            afterSwitch()
        }
        val scope = scopedBranch(name)
        if (!branchGuard.isProtected(scope)) openBranch()
        else unlockProtectedScope(scope, "Unlock branch · " + name) { openBranch() }
    }

    private fun switchWorkspace(name: String) {
        activateWorkspace(name)
    }

    private fun configureBranchProtection(name: String) {
        val scope = scopedBranch(name)
        fun configure() {
            configureProtection(scope, "Protect branch · " + name, "Branch protection saved") {
                if (activeWorkspace.equals(name, true) && !name.equals("Personal", true)) {
                    activateWorkspace("Personal") { addTab(homePage) }
                }
            }
        }
        if (branchGuard.isProtected(scope)) unlockProtectedScope(scope, "Verify current branch lock", ::configure) else configure()
    }

    private fun removeBranchProtection(name: String) {
        val scope = scopedBranch(name)
        if (!branchGuard.isProtected(scope)) {
            Toast.makeText(this, "This branch is not protected", Toast.LENGTH_SHORT).show(); return
        }
        unlockProtectedScope(scope, "Verify branch lock before removal") {
            if (branchGuard.disableAfterPolicyVerified(scope)) {
                Toast.makeText(this, "Branch protection removed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun createWorkspaceDialog() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            Toast.makeText(this, "Update Android System WebView to enable isolated profiles", Toast.LENGTH_LONG).show()
            return
        }
        val field = EditText(this).apply { hint = "e.g. Netlify — STG"; setTextColor(textColor()); setPadding(24, 16, 24, 16) }
        AlertDialog.Builder(this).setTitle("Create separate workspace").setMessage("Each workspace gets its own website login, cookies and site data.")
            .setView(field).setPositiveButton("Create") { _, _ ->
                val name = field.text.toString().trim().take(40)
                if (name.isBlank() || name.equals("Personal", true) || name.equals("Work", true)) {
                    Toast.makeText(this, "Choose another workspace name", Toast.LENGTH_SHORT).show()
                } else {
                    val names = workspaceNames(); names.add(name)
                    prefs.edit().putStringSet("workspaces", names).apply()
                    activateWorkspace(name) { addTab(homePage) }
                }
            }.setNegativeButton("Cancel", null).show()
    }


    private fun openWorkspaceDashboard(name: String) {
        if (!name.equals("Personal", true) && !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            showProfileIsolationMessage()
            return
        }
        activateWorkspace(name) {
            addTab("ezflexz://home")
            workspaceDashboard(name)
        }
    }

    private fun workspaceDashboard(name: String) {
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(background())
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(TextView(this).apply {
            text = name; textSize = 22f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg)
        })
        heading.addView(TextView(this).apply {
            text = "INDEPENDENT WORKSPACE"; textSize = 9f; letterSpacing = 1.1f; setTextColor(muted)
        })
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "DONE"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; setTextColor(accent)
            setPadding(dp(12), dp(10), dp(8), dp(10))
            setOnClickListener { dialog.dismiss() }
        })
        page.addView(header)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(16), 0, dp(24))
        }
        content.addView(TextView(this).apply {
            text = "YOUR RESOURCES"; textSize = 10f; letterSpacing = 1.1f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(muted)
            setPadding(dp(2), dp(4), 0, dp(9))
        })
        val resources = workspaceRepository.resources("$activeProfileId::$name")
        if (resources.isEmpty()) {
            content.addView(TextView(this).apply {
                text = "No resources yet. Add GitHub, Netlify, Drive folders, YouTube Studio or any website."
                textSize = 12f; setTextColor(muted); setPadding(dp(14), dp(14), dp(14), dp(14))
                background = rounded(surfaceColor(), 16f)
            })
        }
        resources.forEach { resource ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(13), dp(12), dp(10), dp(12))
                background = rounded(surfaceColor(), 16f)
            }
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(this).apply {
                text = resource.title; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg)
            })
            labels.addView(TextView(this).apply {
                text = if (resource.type == WorkspaceRepository.ResourceType.DRIVE_FOLDER) "Google Drive folder" else Uri.parse(resource.url).host ?: "Website"
                textSize = 10f; setTextColor(muted); maxLines = 1
            })
            item.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            item.addView(TextView(this).apply {
                text = "OPEN"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; setTextColor(accent)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setOnClickListener { dialog.dismiss(); openWorkspaceResource(name, resource.url) }
            })
            item.addView(TextView(this).apply {
                text = "×"; textSize = 20f; setTextColor(muted); gravity = Gravity.CENTER
                setPadding(dp(10), dp(4), dp(4), dp(4))
                contentDescription = "Remove " + resource.title
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity).setTitle("Remove shortcut?")
                        .setMessage("This removes only the shortcut. It does not delete files or website account data.")
                        .setPositiveButton("Remove") { _, _ ->
                            workspaceRepository.removeResource("$activeProfileId::$name", resource.id)
                            dialog.dismiss(); workspaceDashboard(name)
                        }.setNegativeButton("Cancel", null).show()
                }
            })
            content.addView(item, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }

        val add = TextView(this).apply {
            text = "+  ADD WEBSITE OR DRIVE FOLDER"; textSize = 11f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(accent); gravity = Gravity.CENTER
            setPadding(dp(14), dp(16), dp(14), dp(16))
            background = rounded(Color.parseColor("#292929"), 15f)
            isClickable = true; isFocusable = true
            setOnClickListener { dialog.dismiss(); addWorkspaceResourceDialog(name) }
        }
        content.addView(add, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4); bottomMargin = dp(20) })

        content.addView(TextView(this).apply {
            text = "PRIVATE WORKSPACE NOTES"; textSize = 10f; letterSpacing = 1.1f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(muted)
            setPadding(dp(2), dp(4), 0, dp(9))
        })
        val note = EditText(this).apply {
            hint = "Notes saved only in this branch…"
            setText(workspaceRepository.note("$activeProfileId::$name"))
            setTextColor(fg); setHintTextColor(muted); textSize = 13f
            minLines = 5; maxLines = 12; gravity = Gravity.TOP
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(surfaceColor(), 16f)
        }
        content.addView(note, LinearLayout.LayoutParams(-1, -2))
        content.addView(TextView(this).apply {
            text = "Notes and shortcuts are stored separately for each branch. Website sign-ins stay in that branch's browser profile."
            textSize = 10f; setTextColor(muted); setPadding(dp(3), dp(8), dp(3), 0)
        })
        val save = TextView(this).apply {
            text = "SAVE NOTES"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = rounded(chipColor(), 15f)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setOnClickListener {
                if (workspaceRepository.saveNote("$activeProfileId::$name", note.text.toString())) {
                    Toast.makeText(this@MainActivity, "Notes saved in " + name, Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this@MainActivity, "Could not save notes", Toast.LENGTH_SHORT).show()
            }
        }
        content.addView(save, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        scroll.addView(content)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(page)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(-1, -1)
            setGravity(Gravity.CENTER)
        }
    }

    private fun addWorkspaceResourceDialog(name: String) {
        val title = EditText(this).apply {
            hint = "Name · GitHub, Netlify, YouTube Studio…"
            setTextColor(fg); setHintTextColor(muted); setSingleLine(true)
        }
        val url = EditText(this).apply {
            hint = "Website URL or Drive folder URL"
            setTextColor(fg); setHintTextColor(muted); setSingleLine(true)
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        val type = android.widget.RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val website = RadioButton(this).apply { text = "Website"; setTextColor(fg); id = View.generateViewId(); isChecked = true }
        val drive = RadioButton(this).apply { text = "Drive folder"; setTextColor(fg); id = View.generateViewId() }
        type.addView(website); type.addView(drive)
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(4), dp(20), dp(4))
            addView(title, LinearLayout.LayoutParams(-1, dp(54)))
            addView(url, LinearLayout.LayoutParams(-1, dp(54)))
            addView(type, LinearLayout.LayoutParams(-1, -2))
        }
        val alert = AlertDialog.Builder(this).setTitle("Add to " + name)
            .setMessage("The website opens inside this branch's browser profile. Sign in on the official website.")
            .setView(fields).setPositiveButton("Add", null).setNegativeButton("Cancel", null).create()
        alert.setOnShowListener {
            alert.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val kind = if (drive.isChecked) WorkspaceRepository.ResourceType.DRIVE_FOLDER
                    else WorkspaceRepository.ResourceType.WEBSITE
                if (workspaceRepository.addResource("$activeProfileId::$name", title.text.toString(), url.text.toString(), kind)) {
                    alert.dismiss(); workspaceDashboard(name)
                } else Toast.makeText(this, "Enter a valid website or Drive folder URL", Toast.LENGTH_SHORT).show()
            }
        }
        alert.show()
    }

    private fun openWorkspaceResource(name: String, url: String) {
        activateWorkspace(name) { addTab(url) }
    }

    private fun settingsDialog() {
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(background())
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(12))
            setBackgroundColor(surfaceColor())
        }
        val back = TextView(this).apply {
            text = "‹"; textSize = 30f; gravity = Gravity.CENTER
            setTextColor(fg); contentDescription = "Back"
            setOnClickListener { dialog.dismiss() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(42), dp(46)))
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, 0, 0) }
        heading.addView(TextView(this).apply { text = "Settings"; textSize = 21f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
        heading.addView(TextView(this).apply { text = "MAKE EZ BROWSER YOURS"; textSize = 9f; letterSpacing = 1.2f; setTextColor(muted) })
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "DONE"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(accent); gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener { dialog.dismiss() }
        })
        page.addView(header)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
        }
        fun group(title: String, description: String = ""): LinearLayout {
            content.addView(TextView(this).apply {
                text = title.uppercase(); textSize = 10f; letterSpacing = 1.15f
                typeface = Typeface.DEFAULT_BOLD; setTextColor(accent)
                setPadding(dp(3), dp(18), 0, dp(8))
            })
            if (description.isNotBlank()) content.addView(TextView(this).apply {
                text = description; textSize = 11f; setTextColor(muted)
                setPadding(dp(3), 0, 0, dp(8))
            })
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(surfaceColor(), 18f)
                setPadding(dp(12), dp(4), dp(12), dp(4))
                content.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
            }
        }
        fun row(container: LinearLayout, title: String, detail: String, value: String = "", action: () -> Unit) {
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(7), dp(13), dp(7), dp(13))
                isClickable = true; isFocusable = true
                setBackgroundResource(android.R.drawable.list_selector_background)
                setOnClickListener { action() }
            }
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(this).apply { text = title; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
            labels.addView(TextView(this).apply { text = detail; textSize = 10f; setTextColor(muted); setPadding(0, dp(3), 0, 0) })
            line.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            if (value.isNotBlank()) line.addView(TextView(this).apply {
                text = value; textSize = 11f; setTextColor(accent); gravity = Gravity.CENTER
                maxWidth = dp(116); setPadding(dp(8), dp(6), dp(8), dp(6))
                background = rounded(raisedColor(), 12f)
            })
            line.addView(TextView(this).apply { text = "›"; textSize = 23f; setTextColor(muted); setPadding(dp(8), 0, 0, 0) })
            container.addView(line)
            container.addView(View(this).apply { setBackgroundColor(borderColor()) }, LinearLayout.LayoutParams(-1, dp(1)))
        }

        val appearance = group("Appearance", "A consistent monochrome black interface.")
        prefs.edit().putString("theme_preset", "black").putInt("accent", Color.WHITE).putBoolean("dark", true).apply()
        accent = Color.WHITE
        row(appearance, "Black theme", "Blue themes are removed. EZ Browser uses black, charcoal and white.", "Always on") { Toast.makeText(this, "Black theme is fixed", Toast.LENGTH_SHORT).show() }
        row(appearance, "AMOLED black", "Use pure black surfaces", if (prefs.getBoolean("amoled", false)) "On" else "Off") {
            prefs.edit().putBoolean("amoled", !prefs.getBoolean("amoled", false)).putString("theme_preset", "black").putInt("accent", Color.WHITE).apply()
            dialog.dismiss(); recreate()
        }
        row(appearance, "Text size", "Default website text for new tabs", prefs.getInt("font", 16).toString()) {
            AlertDialog.Builder(this).setTitle("Website text size")
                .setSingleChoiceItems(arrayOf("Small · 14", "Default · 16", "Large · 18", "Extra large · 20"), ((prefs.getInt("font", 16) - 14) / 2).coerceIn(0, 3)) { d, n ->
                    prefs.edit().putInt("font", 14 + n * 2).apply(); d.dismiss(); Toast.makeText(this, "Applies to new tabs", Toast.LENGTH_SHORT).show()
                }.setNegativeButton("Cancel", null).show()
        }

        val browsing = group("Browsing", "Search, startup and website behaviour.")
        row(browsing, "Search engine", "Choose your default search provider", searchEngine) {
            val engines = arrayOf("Google", "Bing", "DuckDuckGo", "Brave")
            AlertDialog.Builder(this).setTitle("Search engine").setSingleChoiceItems(engines, engines.indexOf(searchEngine).coerceAtLeast(0)) { d, n ->
                searchEngine = engines[n]; prefs.edit().putString("engine", searchEngine).apply(); d.dismiss(); dialog.dismiss(); settingsDialog()
            }.setNegativeButton("Cancel", null).show()
        }
        row(browsing, "Homepage", "Set the page opened by Home and new tabs", Uri.parse(homePage).host ?: homePage) {
            val field = EditText(this).apply { setText(homePage); hint = "https://example.com"; setTextColor(fg) }
            AlertDialog.Builder(this).setTitle("Homepage").setView(field).setPositiveButton("Save") { _, _ ->
                val value = field.text.toString().trim()
                if (value.startsWith("https://") || value.startsWith("http://")) {
                    homePage = value; prefs.edit().putString("home", value).apply()
                    dialog.dismiss(); settingsDialog()
                } else Toast.makeText(this, "Enter a valid http or https URL", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancel", null).show()
        }
        row(browsing, "Desktop site", "Request desktop layouts from websites", if (isDesktop) "On" else "Off") { setDesktopMode(!isDesktop); dialog.dismiss() }
        row(browsing, "JavaScript", "Enable scripts for websites in new tabs", if (prefs.getBoolean("javascript", true)) "On" else "Off") {
            val enabled = !prefs.getBoolean("javascript", true)
            prefs.edit().putBoolean("javascript", enabled).apply()
            dialog.dismiss(); settingsDialog()
        }
        row(browsing, "Ad and tracker filtering", "Basic blocklist for known ad domains; some websites may be affected", if (prefs.getBoolean("ad_block_enabled", false)) "On" else "Off") {
            prefs.edit().putBoolean("ad_block_enabled", !prefs.getBoolean("ad_block_enabled", false)).apply()
            dialog.dismiss(); settingsDialog()
        }

        val controls = group("Controls", "Fine-tune how EZ Browser responds.")
        row(controls, "Haptic feedback", "Touch feedback preference", if (prefs.getBoolean("haptics", true)) "On" else "Off") {
            val enabled = !prefs.getBoolean("haptics", true)
            prefs.edit().putBoolean("haptics", enabled).apply()
            dialog.dismiss(); settingsDialog()
        }

        val privacy = group("Privacy & data", "Review stored browsing data and privacy options.")
        row(privacy, "Permissions", "Manage EZ Browser camera, microphone and file access", "Manage") {
            dialog.dismiss()
            val settingsIntent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            try { startActivity(settingsIntent) }
            catch (_: Exception) {
                AlertDialog.Builder(this).setTitle("App permissions")
                    .setMessage("Open Android Settings → Apps → EZ Browser → Permissions to review camera and microphone access. Websites still require a separate in-browser approval.")
                    .setPositiveButton("OK", null).show()
            }
        }
        content.addView(TextView(this).apply {
            text = "EZ Browser · Settings"; textSize = 10f; setTextColor(muted)
            gravity = Gravity.CENTER; setPadding(0, dp(22), 0, dp(8))
        })
        scroll.addView(content)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(page)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(-1, -1)
            setGravity(Gravity.CENTER)
        }
    }

    private fun privacyDialog() {
        val choices = arrayOf("Clear browsing history", "Clear cookies and site data", "Clear cache", "Open private tab")
        AlertDialog.Builder(this).setTitle("Privacy & data").setItems(choices) { _, i ->
            when (i) {
                0 -> { prefs.edit().remove("history").apply(); Toast.makeText(this,"Browsing history cleared",Toast.LENGTH_SHORT).show() }
                1 -> {
                    val currentWeb = active()
                    val profile = if (currentWeb != null && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
                        runCatching { WebViewCompat.getProfile(currentWeb) }.getOrNull() else null
                    val cookies = profile?.cookieManager ?: CookieManager.getInstance()
                    val storage = profile?.webStorage ?: WebStorage.getInstance()
                    storage.deleteAllData()
                    cookies.removeAllCookies {
                        cookies.flush()
                        runOnUiThread { Toast.makeText(this, "Cookies and site storage cleared for this browsing profile", Toast.LENGTH_SHORT).show() }
                    }
                }
                2 -> { tabs.forEach { it.clearCache(true) }; Toast.makeText(this,"Cache cleared",Toast.LENGTH_SHORT).show() }
                3 -> addTab(homePage,true)
            }
        }.show()
    }

    private fun handleSystemBack() {
        if (fullscreenCustomView != null) {
            fullscreenCustomView?.let { (it.parent as? ViewGroup)?.removeView(it) }
            fullscreenCustomView = null
            fullscreenCustomViewCallback?.onCustomViewHidden()
            fullscreenCustomViewCallback = null
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            return
        }
        val web = active()
        when {
            web?.canGoBack() == true -> web.goBack()
            tabs.size > 1 -> closeCurrentTab()
            else -> finish()
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        handleSystemBack()
    }

    override fun onPause() {
        persistProfileTabs()
        tabs.toList().forEach { web -> try { web.onPause() } catch (_: Exception) { } }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        tabs.toList().forEach { web -> try { web.onResume() } catch (_: Exception) { } }
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= 33) backCallback?.let {
            try { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) } catch (_: Exception) { }
        }
        val allProfileTabs = profileTabStates.values.flatMap { it.tabs }
        (tabs.toList() + allProfileTabs).distinct().forEach { web -> destroyBrowserWebView(web) }
        profileTabStates.clear()
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = null
        pendingWebPermission?.deny()
        pendingWebPermission = null
        splashDismissRunnable = null
        tabs.clear()
        tabPrivate.clear()
        tabHome.clear()
        tabGuardIds.clear()
        super.onDestroy()
    }

    private fun Boolean?.orFalse(): Boolean = this ?: false
}

