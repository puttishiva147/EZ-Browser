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
import androidx.webkit.WebViewFeature
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import java.util.UUID
import kotlin.math.sin

class MainActivity : androidx.fragment.app.FragmentActivity() {
    private val fg: Int get() = themePalette().text
    private val muted: Int get() = themePalette().muted
    private lateinit var address: EditText
    private lateinit var host: FrameLayout
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var root: LinearLayout
    private lateinit var top: LinearLayout
    private lateinit var bottom: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var chromeReveal: TextView
    private val tabs = mutableListOf<WebView>()
    private val tabPrivate = mutableListOf<Boolean>()
    private val tabHome = mutableListOf<Boolean>()
    private val tabGuardIds = mutableListOf<String>()
    private lateinit var branchGuard: BranchGuardStore
    private lateinit var workspaceRepository: WorkspaceRepository
    private var current = 0
    private var pageProgress = 0
    private var homePage = "https://www.google.com"
    private var searchEngine = "Google"
    private var isDesktop = false
    private var isDark = true
    private var accent = Color.parseColor("#4B9BFF")
    private var activeWorkspace = "Default"
    private var activeProfileId = "personal"
    private lateinit var profileStore: BrowserProfileStore
    private lateinit var branchProfileStore: BranchProfileStore
    private data class ProfileTabs(val tabs: List<WebView>, val privateTabs: List<Boolean>, val homeTabs: List<Boolean>, val guardIds: List<String>, val current: Int)
    private val profileTabStates = mutableMapOf<String, ProfileTabs>()
    private fun profileStateKey(): String = "$activeProfileId::$activeWorkspace"
    private fun branchTabsKey(): String = "open_tabs_state_${activeWorkspace.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
    private fun branchCurrentTabKey(): String = "open_tabs_current_${activeWorkspace.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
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

    private data class BrowserPalette(
        val name: String, val background: Int, val panel: Int, val surface: Int,
        val card: Int, val raised: Int, val chip: Int, val border: Int,
        val text: Int, val muted: Int, val accent: Int
    )

    private fun paletteFor(key: String): BrowserPalette = when (key) {
        "cobalt" -> BrowserPalette("Cobalt Night", Color.parseColor("#071A36"), Color.parseColor("#B30D2E58"),
            Color.parseColor("#0B2850"), Color.parseColor("#103765"), Color.parseColor("#18508D"),
            Color.parseColor("#205EA3"), Color.parseColor("#2B5C91"), Color.parseColor("#F4F8FF"),
            Color.parseColor("#B2CCEB"), Color.parseColor("#4F8FFF"))
        "ocean" -> BrowserPalette("Ocean Depth", Color.parseColor("#061B2B"), Color.parseColor("#B30C314A"),
            Color.parseColor("#0C293E"), Color.parseColor("#10374F"), Color.parseColor("#14506F"),
            Color.parseColor("#1A6689"), Color.parseColor("#1D526D"), Color.parseColor("#EFFBFF"),
            Color.parseColor("#A8C9D9"), Color.parseColor("#35B8E8"))
        "arctic" -> BrowserPalette("Arctic Blue", Color.parseColor("#07182A"), Color.parseColor("#B3153555"),
            Color.parseColor("#102B46"), Color.parseColor("#173A5C"), Color.parseColor("#24527B"),
            Color.parseColor("#2E6592"), Color.parseColor("#365D80"), Color.parseColor("#F5FAFF"),
            Color.parseColor("#BCD0E5"), Color.parseColor("#83C5FF"))
        "royal" -> BrowserPalette("Royal Blue", Color.parseColor("#09132F"), Color.parseColor("#B3142452"),
            Color.parseColor("#101F46"), Color.parseColor("#172B5D"), Color.parseColor("#203F80"),
            Color.parseColor("#2D519B"), Color.parseColor("#334D82"), Color.parseColor("#F5F6FF"),
            Color.parseColor("#BAC7E8"), Color.parseColor("#7198FF"))
        else -> BrowserPalette("Midnight Blue", Color.parseColor("#061326"), Color.parseColor("#B30D2747"),
            Color.parseColor("#0B1E38"), Color.parseColor("#10294A"), Color.parseColor("#173B67"),
            Color.parseColor("#1C4C80"), Color.parseColor("#24496E"), Color.parseColor("#F3F8FF"),
            Color.parseColor("#A9C3E2"), Color.parseColor("#4B9BFF"))
    }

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
        branchProfileStore = BranchProfileStore(this)
        activeProfileId = profileStore.activeId()
        prefs = if (activeProfileId == "personal") getSharedPreferences("ezflexz_browser", Context.MODE_PRIVATE)
            else getSharedPreferences("ezflexz_browser_profile_$activeProfileId", Context.MODE_PRIVATE)
        branchGuard = BranchGuardStore(this)
        workspaceRepository = WorkspaceRepository(this)
        loadActiveProfilePreferences()
        window.statusBarColor = Color.parseColor("#07090F")
        window.navigationBarColor = Color.parseColor("#07090F")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = OnBackInvokedCallback {
                if (::host.isInitialized && host.isAttachedToWindow) handleSystemBack()
                else if (profileSelectionStage == 2) showProfileSelectionScreen()
                else finish()
            }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(0, backCallback!!)
        }
        // Profile and branch selection are the app's entry flow, not dialogs.
        showProfileSelectionScreen()
    }

    private var profileSelectionStage = 0

    private fun loadActiveProfilePreferences() {
        prefs = if (activeProfileId == "personal") getSharedPreferences("ezflexz_browser", Context.MODE_PRIVATE)
            else getSharedPreferences("ezflexz_browser_profile_$activeProfileId", Context.MODE_PRIVATE)
        chromeManuallyHidden = prefs.getBoolean("chrome_manually_hidden", false)
        isDark = prefs.getBoolean("dark", true)
        accent = prefs.getInt("accent", themePalette().accent)
        isDesktop = prefs.getBoolean("desktop", false)
        searchEngine = prefs.getString("engine", "Google") ?: "Google"
        homePage = prefs.getString("home", "https://www.google.com") ?: "https://www.google.com"
        activeWorkspace = (prefs.getString("workspace_active", "Personal") ?: "Personal")
            .let { if (it == "Default") "Personal" else it }
        prefs.edit().putString("workspace_active", activeWorkspace).apply()
    }

    private fun saveCurrentProfileState() {
        if (!::host.isInitialized || !host.isAttachedToWindow) return
        persistProfileTabs()
        tabs.forEach { runCatching { it.onPause() } }
        profileTabStates[profileStateKey()] = ProfileTabs(
            tabs.toList(), tabPrivate.toList(), tabHome.toList(), tabGuardIds.toList(), current
        )
        host.removeAllViews()
        tabs.clear(); tabPrivate.clear(); tabHome.clear(); tabGuardIds.clear()
    }

    private fun enterBrowserForSelectedBranch() {
        profileSelectionStage = 0
        buildUi()
        showBrandSplash()
        val saved = profileTabStates.remove(profileStateKey())
        if (saved != null) {
            tabs.addAll(saved.tabs)
            tabPrivate.addAll(saved.privateTabs)
            tabHome.addAll(saved.homeTabs)
            tabGuardIds.addAll(saved.guardIds)
            current = saved.current.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
            if (tabs.isEmpty()) addTab("ezflexz://home") else showActive()
            tabs.forEach { runCatching { it.onResume() } }
        } else {
            restoreProfileTabs()
        }
        if (chromeManuallyHidden) setChromeVisible(false)
    }

    private fun makeSelectionPage(title: String, subtitle: String): LinearLayout {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#07090F"))
            setPadding(dp(22), dp(18), dp(22), dp(20))
            clipToPadding = false
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    view.setPadding(dp(22) + bars.left, dp(18) + bars.top,
                        dp(22) + bars.right, dp(20) + bars.bottom)
                } else {
                    view.setPadding(dp(22) + insets.systemWindowInsetLeft,
                        dp(18) + insets.systemWindowInsetTop,
                        dp(22) + insets.systemWindowInsetRight,
                        dp(20) + insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(12), 0, dp(24))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "EZ Browser official logo"
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(66), dp(66)))
        header.addView(TextView(this).apply {
            text = title
            textSize = 25f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(5))
        })
        header.addView(TextView(this).apply {
            text = subtitle
            textSize = 12f
            setTextColor(Color.parseColor("#9EABC0"))
            gravity = Gravity.CENTER
        })
        page.addView(header)
        return page
    }

    private fun selectionButton(label: String, primary: Boolean = false, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setTextColor(if (primary) Color.WHITE else Color.parseColor("#D5DEEC"))
            background = rounded(if (primary) Color.parseColor("#245AA6") else Color.parseColor("#151D2B"), 16f)
            setPadding(dp(18), dp(15), dp(18), dp(15))
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }

    private fun profileCard(profile: BrowserProfileStore.Profile, manage: Boolean, onClick: () -> Unit): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = rounded(Color.parseColor("#111927"), 18f)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        val avatar = TextView(this).apply {
            text = profile.avatar
            textSize = 31f
            gravity = Gravity.CENTER
            background = rounded(Color.parseColor("#202D42"), 17f)
        }
        card.addView(avatar, LinearLayout.LayoutParams(dp(64), dp(64)))
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(8), 0)
        }
        labels.addView(TextView(this).apply {
            text = profile.name
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        labels.addView(TextView(this).apply {
            text = profile.title
            textSize = 11f
            setTextColor(Color.parseColor("#9EABC0"))
            maxLines = 2
        })
        card.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        if (manage) card.addView(TextView(this).apply {
            text = "EDIT"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#8DBBFF"))
            setPadding(dp(8), dp(8), dp(4), dp(8))
        })
        return card
    }

    private fun showProfileSelectionScreen() {
        if (profileSelectionStage == 0 && ::host.isInitialized && host.isAttachedToWindow) saveCurrentProfileState()
        profileSelectionStage = 1
        val page = makeSelectionPage("Who's watching?", "Choose a profile to continue")
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(16))
        }
        profileStore.all().forEach { profile ->
            val card = profileCard(profile, false) { selectProfileForEntry(profile.id) }
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(11) })
        }
        scroll.addView(list)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(selectionButton("MANAGE PROFILES") { showProfileManagementScreen() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        page.addView(TextView(this).apply {
            text = "From EZflexz"
            textSize = 10f
            letterSpacing = .12f
            setTextColor(Color.parseColor("#77869D"))
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(2))
        })
        setContentView(page)
    }

    private fun selectProfileForEntry(id: String) {
        if (id != activeProfileId && !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            showProfileIsolationMessage()
            return
        }
        activeProfileId = id
        profileStore.setActive(id)
        loadActiveProfilePreferences()
        showBranchSelectionScreen()
    }

    private fun showBranchSelectionScreen() {
        profileSelectionStage = 2
        val profile = profileStore.get(activeProfileId)
        val page = makeSelectionPage("Choose your branch", "${profile.avatar}  ${profile.name} · Select a separate browsing space")
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val branches = workspaceNames().toList().sortedWith(compareBy<String> { it != "Personal" }.thenBy { it.lowercase() })
        branches.forEach { branchKey ->
            val meta = branchProfileStore.get(activeProfileId, branchKey)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(14), dp(14), dp(14))
                background = rounded(Color.parseColor("#111927"), 18f)
                isClickable = true
                isFocusable = true
                setOnClickListener { selectBranchForEntry(branchKey) }
            }
            card.addView(TextView(this).apply {
                text = meta.avatar
                textSize = 29f
                gravity = Gravity.CENTER
                background = rounded(Color.parseColor("#202D42"), 16f)
            }, LinearLayout.LayoutParams(dp(58), dp(58)))
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(13), 0, 0, 0) }
            labels.addView(TextView(this).apply {
                text = meta.name
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            labels.addView(TextView(this).apply {
                text = meta.title + if (meta.description.isNotBlank()) " · " + meta.description else ""
                textSize = 10f
                setTextColor(Color.parseColor("#9EABC0"))
                maxLines = 2
            })
            card.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            if (branchGuard.isProtected(scopedBranch(branchKey))) {
                card.addView(TextView(this).apply { text = "🔒"; textSize = 15f; setPadding(dp(8), 0, 0, 0) })
            }
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(11) })
        }
        scroll.addView(list)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(selectionButton("+  ADD BRANCH") { showBranchEditorScreen(null) },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        page.addView(selectionButton("MANAGE BRANCH DETAILS") { showBranchManagementScreen() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        page.addView(selectionButton("BACK TO PROFILES") { showProfileSelectionScreen() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        setContentView(page)
    }

    private fun selectBranchForEntry(branchKey: String) {
        if (!branchKey.equals("Personal", true) && !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            showProfileIsolationMessage()
            return
        }
        fun enter() {
            activeWorkspace = branchKey
            prefs.edit().putString("workspace_active", branchKey).apply()
            enterBrowserForSelectedBranch()
        }
        val scope = scopedBranch(branchKey)
        if (branchGuard.isProtected(scope)) unlockProtectedScope(scope, "Unlock branch · " + branchProfileStore.get(activeProfileId, branchKey).name, ::enter)
        else enter()
    }

    private fun showProfileManagementScreen() {
        val page = makeSelectionPage("Manage profiles", "Edit profile identity and add another profile")
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        profileStore.all().forEach { profile ->
            val card = profileCard(profile, true) { showProfileEditorScreen(profile.id) }
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        }
        scroll.addView(list)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(selectionButton("+  ADD PROFILE", true) { showProfileEditorScreen(null) })
        page.addView(selectionButton("BACK") { showProfileSelectionScreen() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        setContentView(page)
    }

    private fun addEditorField(label: String, value: String, multiline: Boolean = false): Pair<LinearLayout, EditText> {
        val group = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(14)) }
        group.addView(TextView(this).apply {
            text = label.uppercase()
            textSize = 9f
            letterSpacing = 1f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#9EABC0"))
            setPadding(dp(2), 0, 0, dp(7))
        })
        val input = EditText(this).apply {
            setText(value)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#77869D"))
            textSize = 14f
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = rounded(Color.parseColor("#151F30"), 13f)
            if (multiline) { minLines = 3; maxLines = 5; gravity = Gravity.TOP }
            else setSingleLine(true)
        }
        group.addView(input, LinearLayout.LayoutParams(-1, -2))
        return group to input
    }

    private fun showProfileEditorScreen(id: String?) {
        val existing = id?.let { profileStore.get(it) }
        val page = makeSelectionPage(if (existing == null) "Create profile" else "Edit profile",
            "Personalise this browser profile")
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(18)) }
        val nameField = addEditorField("Profile name", existing?.name ?: "")
        val titleField = addEditorField("Title", existing?.title ?: "Your space")
        val bioField = addEditorField("About this profile", existing?.bio ?: "", true)
        form.addView(nameField.first); form.addView(titleField.first); form.addView(bioField.first)
        val avatarLabel = TextView(this).apply {
            text = "PROFILE AVATAR"
            textSize = 9f
            letterSpacing = 1f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#9EABC0"))
            setPadding(dp(2), 0, 0, dp(8))
        }
        form.addView(avatarLabel)
        val avatar = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, PROFILE_AVATARS)
            setSelection(PROFILE_AVATARS.indexOf(existing?.avatar ?: "🙂").coerceAtLeast(0))
        }
        form.addView(avatar, LinearLayout.LayoutParams(-1, dp(48)))
        scroll.addView(form)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(selectionButton(if (existing == null) "CREATE PROFILE" else "SAVE PROFILE", true) {
            val name = nameField.second.text.toString().trim()
            if (name.isBlank() || profileStore.all().any { it.id != id && it.name.equals(name, true) }) {
                Toast.makeText(this, "Enter a unique profile name", Toast.LENGTH_SHORT).show()
            } else {
                if (existing == null) {
                    if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                        showProfileIsolationMessage()
                        return@selectionButton
                    }
                    val created = profileStore.create(name, avatar.selectedItem.toString(),
                        titleField.second.text.toString(), bioField.second.text.toString())
                    activeProfileId = created.id
                    profileStore.setActive(created.id)
                    loadActiveProfilePreferences()
                    showBranchSelectionScreen()
                } else {
                    profileStore.update(existing.id, name, avatar.selectedItem.toString(),
                        titleField.second.text.toString(), bioField.second.text.toString())
                    showProfileManagementScreen()
                }
            }
        })
        page.addView(selectionButton("CANCEL") { showProfileManagementScreen() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        setContentView(page)
    }

    private fun showBranchManagementScreen() {
        if (::host.isInitialized && host.isAttachedToWindow) saveCurrentProfileState()
        val page = makeSelectionPage("Your branches", "Manage the identity and details of each browsing space")
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        workspaceNames().toList().sorted().forEach { branchKey ->
            val meta = branchProfileStore.get(activeProfileId, branchKey)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(13), dp(14), dp(13))
                background = rounded(Color.parseColor("#111927"), 18f)
            }
            card.addView(TextView(this).apply {
                text = meta.avatar; textSize = 28f; gravity = Gravity.CENTER
                background = rounded(Color.parseColor("#202D42"), 16f)
            }, LinearLayout.LayoutParams(dp(56), dp(56)))
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
            labels.addView(TextView(this).apply { text = meta.name; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
            labels.addView(TextView(this).apply { text = meta.title; textSize = 10f; setTextColor(Color.parseColor("#9EABC0")) })
            card.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(TextView(this).apply {
                text = "OPEN"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#8DBBFF"))
                setPadding(dp(7), dp(10), dp(7), dp(10))
                setOnClickListener { selectBranchForEntry(branchKey) }
            })
            card.addView(TextView(this).apply {
                text = "EDIT"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#8DBBFF"))
                setPadding(dp(7), dp(10), dp(4), dp(10))
                setOnClickListener { showBranchEditorScreen(branchKey) }
            })
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        }
        scroll.addView(list)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(selectionButton("+  ADD BRANCH") { showBranchEditorScreen(null) })
        page.addView(selectionButton("BACK TO BROWSER") {
            if (::host.isInitialized && !host.isAttachedToWindow) enterBrowserForSelectedBranch()
            else showBranchSelectionScreen()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        setContentView(page)
    }

    private fun showBranchEditorScreen(branchKey: String?) {
        val existing = branchKey?.let { branchProfileStore.get(activeProfileId, it) }
        val page = makeSelectionPage(if (existing == null) "Create branch" else "Edit branch",
            "Set the branch name, title and description")
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val nameField = addEditorField("Branch name", existing?.name ?: "")
        val titleField = addEditorField("Title", existing?.title ?: "Browser branch")
        val descriptionField = addEditorField("About this branch", existing?.description ?: "", true)
        form.addView(nameField.first); form.addView(titleField.first); form.addView(descriptionField.first)
        form.addView(TextView(this).apply {
            text = "BRANCH ICON"; textSize = 9f; letterSpacing = 1f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#9EABC0"))
        })
        val avatars = arrayOf("🙂", "💼", "🎓", "🚀", "🎨", "⭐", "▣", "🔒")
        val avatar = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, avatars)
            setSelection(avatars.indexOf(existing?.avatar ?: "▣").coerceAtLeast(0))
        }
        form.addView(avatar, LinearLayout.LayoutParams(-1, dp(48)))
        scroll.addView(form)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(selectionButton(if (existing == null) "CREATE BRANCH" else "SAVE BRANCH", true) {
            val name = nameField.second.text.toString().trim()
            if (name.isBlank()) {
                Toast.makeText(this, "Enter a branch name", Toast.LENGTH_SHORT).show()
            } else if (existing == null && workspaceNames().any { branchProfileStore.get(activeProfileId, it).name.equals(name, true) }) {
                Toast.makeText(this, "A branch with this name already exists", Toast.LENGTH_SHORT).show()
            } else {
                val key = branchKey ?: "branch_" + UUID.randomUUID().toString().take(10)
                if (branchKey == null) {
                    val names = workspaceNames()
                    names.add(key)
                    prefs.edit().putStringSet("workspaces", names).apply()
                }
                branchProfileStore.update(activeProfileId, key, BranchProfileStore.BranchProfile(
                    name, titleField.second.text.toString(), descriptionField.second.text.toString(), avatar.selectedItem.toString()
                ))
                if (branchKey == null) showBranchSelectionScreen() else showBranchManagementScreen()
            }
        })
        page.addView(selectionButton("CANCEL") {
            if (branchKey == null) showBranchSelectionScreen() else showBranchManagementScreen()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        setContentView(page)
    }


    private fun showBrandSplash() {
        val decor = window.decorView as? ViewGroup ?: return

        // Keep the splash in the original dark visual language and reuse the
        // exact launcher mark. This overlay is only a startup animation.
        val overlay = FrameLayout(this).apply {
            isClickable = true
            isFocusable = true
            setBackgroundColor(Color.parseColor("#07090F"))
            alpha = 1f
            elevation = dp(24).toFloat()
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }

        val markStage = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#101827"))
                setStroke(dp(1), Color.parseColor("#263B5B"))
            }
            alpha = 0f
            scaleX = 0.78f
            scaleY = 0.78f
        }
        val mark = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "EZ Browser official logo"
        }
        markStage.addView(mark, FrameLayout.LayoutParams(dp(116), dp(116), Gravity.CENTER))
        content.addView(markStage, LinearLayout.LayoutParams(dp(152), dp(152)))

        val brand = TextView(this).apply {
            text = "From EZflexz"
            textSize = 14f
            letterSpacing = 0.12f
            setTextColor(Color.parseColor("#E7EDF7"))
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            alpha = 0f
            translationY = dp(9).toFloat()
        }
        content.addView(brand, LinearLayout.LayoutParams(-2, dp(34)).apply {
            topMargin = dp(18)
        })

        overlay.addView(content, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        decor.addView(overlay, ViewGroup.LayoutParams(-1, -1))

        markStage.animate()
            .alpha(1f).scaleX(1.04f).scaleY(1.04f)
            .setDuration(620)
            .setInterpolator(android.view.animation.OvershootInterpolator(0.75f))
            .withEndAction {
                markStage.animate().scaleX(1f).scaleY(1f)
                    .setDuration(180)
                    .setInterpolator(android.view.animation.DecelerateInterpolator())
                    .start()
            }
            .start()

        brand.animate()
            .alpha(1f).translationY(0f)
            .setStartDelay(260)
            .setDuration(460)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()

        val dismiss = Runnable {
            brand.animate().alpha(0f).translationY(-dp(5).toFloat()).setDuration(150).start()
            markStage.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f)
                .setDuration(180)
                .withEndAction {
                    overlay.animate().alpha(0f).setDuration(160)
                        .withEndAction {
                            (overlay.parent as? ViewGroup)?.removeView(overlay)
                            splashDismissRunnable = null
                        }
                        .start()
                }
                .start()
        }
        splashDismissRunnable = dismiss
        overlay.postDelayed(dismiss, 1750L)
    }

    private fun persistProfileTabs() {
        val array = org.json.JSONArray()
        tabs.forEachIndexed { index, web ->
            if (tabPrivate.getOrNull(index) != true) {
                val url = if (tabHome.getOrNull(index) == true) "ezflexz://home" else web.url?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                if (url != null) array.put(org.json.JSONObject().put("url",url).put("home",tabHome.getOrNull(index)==true))
            }
        }
        prefs.edit().putString(branchTabsKey(), array.toString())
            .putInt(branchCurrentTabKey(), current.coerceAtLeast(0)).apply()
    }

    private fun restoreProfileTabs() {
        val legacy = if (activeWorkspace.equals("Personal", true)) prefs.getString("open_tabs_state", null) else null
        val raw = prefs.getString(branchTabsKey(), legacy)
        if (raw.isNullOrBlank()) { addTab("ezflexz://home"); return }
        val saved = runCatching { org.json.JSONArray(raw) }.getOrNull()
        if (saved == null || saved.length()==0) { addTab("ezflexz://home"); return }
        val limit=minOf(saved.length(),MAX_TABS)
        for (i in 0 until limit) {
            val item=saved.optJSONObject(i) ?: continue
            val url=item.optString("url","ezflexz://home")
            if (url=="ezflexz://home" || url.startsWith("https://") || url.startsWith("http://")) addTab(url)
        }
        if (tabs.isEmpty()) addTab("ezflexz://home")
        current=prefs.getInt(branchCurrentTabKey(), prefs.getInt("open_tabs_current",0)).coerceIn(0,tabs.lastIndex)
        showActive()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // One consistent rounded language across the entire browser UI.
    // Small controls become soft capsules/circles; cards keep generous rounded corners.
    private fun rounded(color: Int, radius: Float = 24f): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(maxOf(22, radius.toInt())).toFloat() }

    private fun buildUi() {
        root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(background()) }
        // Respect status bar, gesture/3-button navigation, display cutouts and the keyboard.
        // Insets are applied once to the app root so controls never sit beneath system UI.
        root.clipToPadding = false
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            } else {
                view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        top = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(14),dp(6),dp(14),dp(5)); setBackgroundColor(background()) }
        val brand = LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
            setPadding(2, 2, 2, 5)
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            contentDescription = "EZ Browser official logo"
            background = rounded(Color.parseColor("#0B0D12"), 14f)
            elevation = dp(5).toFloat()
        }
        brand.addView(logo,LinearLayout.LayoutParams(dp(36),dp(36)))
        val info=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(11),0,0,0) }
        titleText=TextView(this).apply { text="EZ Browser"; textSize=14f; setTextColor(textColor()); typeface=Typeface.DEFAULT_BOLD; maxLines=1; isSingleLine=true; ellipsize=android.text.TextUtils.TruncateAt.END; includeFontPadding=false }
        info.addView(titleText)
        info.addView(TextView(this).apply { text="FAST  ·  PRIVATE  ·  YOUR WEB"; textSize=9f; setTextColor(muted); letterSpacing=.1f })
        brand.addView(info,LinearLayout.LayoutParams(0,-2,1f))
        brand.addView(TextView(this).apply {
            val profile = profileStore.get(activeProfileId)
            text = "${profile.avatar} ${profile.name}"
            textSize=11f; setTextColor(accent); maxWidth=dp(110); maxLines=1
            ellipsize=android.text.TextUtils.TruncateAt.END; gravity=Gravity.CENTER
            setPadding(dp(8),dp(8),dp(8),dp(8)); background=rounded(surfaceColor(),14f)
            minHeight=dp(40); contentDescription="Switch browser profile"
            setOnClickListener { profileDialog() }
        })
        val hideChrome = ImageView(this).apply {
            setImageResource(R.drawable.ic_visibility_off)
            imageTintList = android.content.res.ColorStateList.valueOf(muted)
            contentDescription = "Hide browser bars"
            isClickable = true; isFocusable = true
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { setChromeVisible(false, userInitiated = true) }
        }
        brand.addView(hideChrome, LinearLayout.LayoutParams(dp(40), dp(40)))
        brand.addView(TextView(this).apply { text="◉  "+branchProfileStore.get(activeProfileId, activeWorkspace).name; textSize=12f; setTextColor(accent); maxWidth=dp(124); maxLines=1; ellipsize=android.text.TextUtils.TruncateAt.END; gravity=Gravity.CENTER; setPadding(dp(9),dp(8),dp(9),dp(8)); background=rounded(surfaceColor(),14f); minHeight=dp(40); minWidth=dp(64); setOnClickListener{workspaceDialog()} })
        top.addView(brand)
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
        bottom=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER
            setPadding(dp(8),dp(6),dp(8),dp(6)); background=rounded(themePalette().surface,32f); elevation=dp(12).toFloat()
        }
        fun nav(g:String,t:String,fn:()->Unit) {
            val iconRes = when (t) {
                "Back" -> R.drawable.ic_back
                "Forward" -> R.drawable.ic_forward
                "Home" -> R.drawable.ic_home
                "New tab" -> R.drawable.ic_add
                "Tabs" -> R.drawable.ic_tabs
                "Side panel" -> R.drawable.ic_side_panel
                else -> R.drawable.ic_menu
            }
            val v=LinearLayout(this).apply {
                orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER
                minimumHeight=dp(58); minimumWidth=dp(42); setPadding(dp(1),dp(4),dp(1),dp(4))
                isClickable=true; isFocusable=true
                contentDescription=t
                background=rounded(Color.TRANSPARENT,14f)
                setOnClickListener {
                    if (prefs.getBoolean("haptics", true)) performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                    animate().scaleX(.93f).scaleY(.93f).setDuration(65).withEndAction {
                        animate().scaleX(1f).scaleY(1f).setDuration(105).start()
                    }.start()
                    fn()
                }
            }
            val iconHolder=FrameLayout(this).apply {
                background=rounded(if(t=="Home") chipColor() else Color.parseColor("#18243A"),999f)
                elevation=dp(2).toFloat()
            }
            iconHolder.addView(ImageView(this).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(if (t == "Home") accent else textColor())
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                scaleType=ImageView.ScaleType.CENTER_INSIDE
            },FrameLayout.LayoutParams(dp(23),dp(23),Gravity.CENTER))
            v.addView(iconHolder,LinearLayout.LayoutParams(dp(38),dp(34)))
            v.addView(TextView(this).apply {
                text=if(t=="Tabs") "Tabs " + tabs.size else t
                textSize=8.5f; gravity=Gravity.CENTER
                setTextColor(if(t=="Home") accent else muted)
                maxLines=1; includeFontPadding=false
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(-1,dp(17)))
            bottom.addView(v,LinearLayout.LayoutParams(0,dp(58),1f))
        }
        nav("‹","Back"){active()?.let{if(it.canGoBack())it.goBack()}}
        nav("›","Forward"){active()?.let{if(it.canGoForward())it.goForward()}}
        nav("⌂","Home"){openHome()}
        nav("+","New tab"){addTab("ezflexz://home")}
        nav("▢","Tabs"){showTabs()}
        nav("▤","Side panel"){sidePanelDialog()}
        nav("⋯","Menu"){menu()}
        root.addView(bottom);setContentView(root)
        top.setOnClickListener { setChromeVisible(true, userInitiated = true) }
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
        if (::bottom.isInitialized) {
            val tabItem = bottom.getChildAt(4) as? LinearLayout
            val label = tabItem?.getChildAt(1) as? TextView
            label?.text = "Tabs ${tabs.size}"
        }
    }

    @Suppress("SetJavaScriptEnabled")
    private fun addTab(url: String, incognito: Boolean = false) {
        if (tabs.size >= MAX_TABS) {
            Toast.makeText(this, "EZ Browser supports up to $MAX_TABS open tabs. Close a tab to continue.", Toast.LENGTH_LONG).show()
            showTabs()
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
        if (!incognito && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            val webProfile = when {
                activeWorkspace.equals("Personal", true) && activeProfileId == "personal" -> null
                activeWorkspace.equals("Personal", true) -> profileId("personal")
                else -> profileId(activeWorkspace)
            }
            if (webProfile != null) try { WebViewCompat.setProfile(web, webProfile) }
            catch (_: Exception) { Toast.makeText(this, "Could not open isolated profile session", Toast.LENGTH_LONG).show() }
        }
        web.setBackgroundColor(background())
        web.setOnScrollChangeListener { _, _, y, _, oldY ->
            if (y > oldY + dp(8)) setChromeVisible(false)
            else if (y < oldY - dp(8)) setChromeVisible(true)
        }
        web.settings.javaScriptEnabled = prefs.getBoolean("javascript", true)
        web.settings.domStorageEnabled = true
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
                if (parsed.scheme == "ezflexz" && parsed.host == "home") { view?.loadDataWithBaseURL("https://ezflexz.local/",homeHtml(),"text/html","UTF-8",null); return true }
                if (parsed.scheme == "http" || parsed.scheme == "https") return false
                return try { startActivity(Intent(Intent.ACTION_VIEW, parsed)); true } catch (_: Exception) { true }
            }
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) { if(view==active()){address.setText(if(url?.startsWith("data:")==true) "" else url ?: "");progressBar.progress=5} }
            override fun onPageFinished(view: WebView?, url: String?) {
                if (view == active()) { address.setText(if(url?.startsWith("data:")==true) "" else url ?: ""); progressBar.progress=100 }
                if (view != null && isDesktop && url?.startsWith("http") == true) applyDesktopViewport(view)
                val tabIndex = if (view == null) -1 else tabs.indexOf(view)
                if (tabIndex >= 0 && url != null && !tabPrivate[tabIndex] && !url.startsWith("data:")) {
                    val h = prefs.getStringSet("history", emptySet())?.toMutableSet() ?: mutableSetOf()
                    h.add(url)
                    prefs.edit().putStringSet("history", h).apply()
                }
            }
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return false
                if (u.scheme == "ezflexz" && u.host == "search") { navigate(u.getQueryParameter("q") ?: ""); return true }
                if (u.scheme == "http" || u.scheme == "https") return false
                return try { startActivity(Intent(Intent.ACTION_VIEW, u)); true } catch (_: Exception) { true }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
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
                val chooser = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = fileChooserParams?.acceptTypes
                        ?.firstOrNull { it.isNotBlank() && !it.startsWith(".") }
                        ?.substringBefore(';') ?: "*/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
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
                                if (androidPermissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) request.grant(requested)
                                else requestPermissions(androidPermissions.toTypedArray(), webPermissionRequestCode)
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
                val request = DownloadManager.Request(Uri.parse(downloadUrl))
                    .setMimeType(mime)
                    .addRequestHeader("User-Agent", userAgent)
                    .setTitle(URLUtil.guessFileName(downloadUrl, disposition, mime))
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, URLUtil.guessFileName(downloadUrl, disposition, mime))
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) { Toast.makeText(this, "Download could not start", Toast.LENGTH_SHORT).show() }
        }
        tabs.add(web); tabPrivate.add(incognito); tabHome.add(url == "ezflexz://home"); tabGuardIds.add(UUID.randomUUID().toString()); current = tabs.lastIndex
        showActive()
        if (url != "ezflexz://home") web.loadUrl(url)
        updateTabCount()
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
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
            if (allGranted) request.grant(request.resources) else request.deny()
        }
    }

    private fun showActive() {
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
            address.setText(active()?.url ?: "")
            titleText.text = "Split view · 2 pages"
            return
        }
        if (tabHome.getOrNull(current) == true) {
            host.addView(buildNativeHome(), FrameLayout.LayoutParams(-1, -1))
            attachChromeReveal()
            address.setText("")
            titleText.text = "EZ Browser"
        } else active()?.let {
            host.addView(it, FrameLayout.LayoutParams(-1, -1))
            attachChromeReveal()
            it.alpha = 0.94f
            it.animate().alpha(1f).setDuration(140).start()
            address.setText(it.url ?: "")
            titleText.text = if (tabPrivate.getOrNull(current) == true) "Private browsing" else (it.title ?: "EZ Browser")
        }
    }

    private fun openHome() {
        if (tabs.isEmpty()) { addTab("ezflexz://home"); return }
        tabHome[current] = true
        active()?.stopLoading()
        showActive()
    }

    private fun buildNativeHome(): View {
        val palette = when (prefs.getInt("home_wallpaper", 0)) {
            1 -> intArrayOf(Color.rgb(7,38,57), Color.rgb(23,79,91), Color.rgb(7,16,32))
            2 -> intArrayOf(Color.rgb(48,26,72), Color.rgb(22,43,79), Color.rgb(7,14,31))
            3 -> intArrayOf(Color.rgb(74,42,29), Color.rgb(37,59,72), Color.rgb(8,16,29))
            else -> intArrayOf(Color.rgb(13,31,54), Color.rgb(28,49,78), Color.rgb(7,14,29))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            val selectedWallpaper = prefs.getString("home_wallpaper_uri", null)
            val photo = selectedWallpaper?.let { uri -> runCatching { contentResolver.openInputStream(Uri.parse(uri))?.use { android.graphics.BitmapFactory.decodeStream(it) } }.getOrNull() }
            background = if (photo != null) android.graphics.drawable.BitmapDrawable(resources, photo)
                else android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, palette)
            setOnScrollChangeListener { _, _, y, _, oldY -> if (y > oldY + dp(8)) setChromeVisible(false) else if (y < oldY - dp(8)) setChromeVisible(true) }
        }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(28)) }
        fun text(value: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false) = TextView(this).apply {
            text = value; textSize = size; setTextColor(color); if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        fun glass() = rounded(Color.argb(40,255,255,255),22f).apply { setStroke(dp(1),Color.argb(38,255,255,255)) }
        val head = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        head.addView(text("EZ BROWSER",11f,Color.WHITE,true),LinearLayout.LayoutParams(0,-2,1f))
        head.addView(text("PERSONALIZE  ⚙",10f).apply { setPadding(dp(12),dp(10),dp(12),dp(10)); background=glass(); setOnClickListener { homePersonalizeDialog() } })
        body.addView(head)
        val hour=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        body.addView(text(when(hour){in 5..11->"Good morning";in 12..16->"Good afternoon";in 17..21->"Good evening";else->"Welcome back"},15f).apply { gravity=Gravity.CENTER; setPadding(0,dp(35),0,dp(4)) })
        body.addView(TextClock(this).apply { format12Hour="h:mm";format24Hour="HH:mm";textSize=58f;gravity=Gravity.CENTER;setTextColor(Color.WHITE);typeface=Typeface.create("sans-serif-light",0);includeFontPadding=false },LinearLayout.LayoutParams(-1,-2))
        body.addView(TextClock(this).apply { format12Hour="EEEE, d MMMM";format24Hour="EEEE, d MMMM";textSize=13f;gravity=Gravity.CENTER;setTextColor(Color.argb(210,255,255,255));setPadding(0,dp(4),0,dp(24)) })
        val search=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            background=glass()
            setPadding(dp(14),0,dp(9),0)
            minimumHeight=dp(58)
        }
        search.addView(text("⌕",25f).apply {
            gravity=Gravity.CENTER
            includeFontPadding=false
        },LinearLayout.LayoutParams(dp(34),-1))
        val homeQuery=EditText(this).apply {
            hint="Search or enter URL"
            setHintTextColor(Color.argb(190,255,255,255))
            setTextColor(Color.WHITE)
            textSize=14f
            isSingleLine=true
            maxLines=1
            includeFontPadding=false
            gravity=Gravity.CENTER_VERTICAL or Gravity.START
            imeOptions=EditorInfo.IME_ACTION_GO
            inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setPadding(dp(7),0,dp(5),0)
            background=null
            setSelectAllOnFocus(false)
            setOnEditorActionListener { _, action, _ ->
                if(action==EditorInfo.IME_ACTION_GO || action==EditorInfo.IME_ACTION_DONE) {
                    val query=text.toString().trim()
                    if(query.isNotEmpty()) { tabHome[current]=false; navigate(query) }
                    true
                } else false
            }
        }
        search.addView(homeQuery,LinearLayout.LayoutParams(0,-1,1f))
        val go=FrameLayout(this).apply {
            isClickable=true
            isFocusable=true
            contentDescription="Go"
            background=rounded(Color.argb(42,255,255,255),999f)
            addView(text("↗",19f).apply {
                gravity=Gravity.CENTER
                includeFontPadding=false
            },FrameLayout.LayoutParams(-1,-1,Gravity.CENTER))
            setOnClickListener {
                val query=homeQuery.text.toString().trim()
                if(query.isNotEmpty()) { tabHome[current]=false; navigate(query) }
                else {
                    homeQuery.requestFocus()
                    (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                        .showSoftInput(homeQuery,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                }
            }
        }
        search.addView(go,LinearLayout.LayoutParams(dp(38),dp(38)).apply { marginStart=dp(5) })
        search.setOnClickListener {
            homeQuery.requestFocus()
            (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .showSoftInput(homeQuery,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
        body.addView(search,LinearLayout.LayoutParams(-1,dp(58)).apply { bottomMargin=dp(22) })
        data class Dock(val name:String,val url:String,val icon:Int)
        val links= mutableListOf(
            Dock("YouTube","https://youtube.com",R.drawable.brand_youtube),Dock("Gmail","https://mail.google.com",R.drawable.brand_gmail),
            Dock("Google","https://google.com",R.drawable.brand_google),Dock("GitHub","https://github.com",R.drawable.brand_github),
            Dock("Drive","https://drive.google.com",R.drawable.brand_drive),Dock("ChatGPT","https://chatgpt.com",R.drawable.brand_openai),
            Dock("Claude","https://claude.ai",R.drawable.brand_claude),Dock("AppKart","https://appkart-bay.vercel.app/",R.drawable.ic_open_in_new),
            Dock("Add","",R.drawable.ic_add))
        links.addAll(readPinnedShortcuts().map { Dock(it.first,it.second,R.drawable.ic_open_in_new) })
        val floatingField = FloatingShortcutField(this).apply {
            contentDescription = "Floating website shortcuts"
            links.forEach { item ->
                val bubble = FrameLayout(this@MainActivity).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.argb(42, 238, 244, 255))
                        setStroke(dp(1), Color.argb(72, 220, 230, 255))
                    }
                    elevation = dp(5).toFloat()
                    isClickable = true
                    isFocusable = true
                    contentDescription = item.name
                    val iconView = ImageView(this@MainActivity).apply {
                        setImageResource(item.icon)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        contentDescription = item.name
                    }
                    addView(iconView, FrameLayout.LayoutParams(dp(27), dp(27), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(13) })
                    addView(TextView(this@MainActivity).apply {
                        text = item.name
                        textSize = 9f
                        maxLines = 1
                        gravity = Gravity.CENTER
                        includeFontPadding = false
                        setTextColor(Color.WHITE)
                        setShadowLayer(3f, 0f, 1f, Color.BLACK)
                    }, FrameLayout.LayoutParams(dp(68), dp(19), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(8) })
                    setOnClickListener {
                        if (item.name == "Add") createShortcutDialog()
                        else { tabHome[current] = false; navigate(item.url) }
                    }
                }
                addBubble(bubble)
            }
        }
        body.addView(text("FLOATING SHORTCUTS",10f,Color.WHITE,true),LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(7) })
        body.addView(floatingField,LinearLayout.LayoutParams(-1,dp(258)).apply { bottomMargin=dp(5) })
        body.addView(text("AT A GLANCE",10f,Color.WHITE,true),LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(22);bottomMargin=dp(9) })
        val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        val battery=registerReceiver(null,android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level=battery?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL,-1)?:-1
        val scale=battery?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE,100)?:100
        val pct=if(level>=0&&scale>0) "${level*100/scale}%" else "—"
        row.addView(text("▰  BATTERY\n$pct",13f).apply { background=glass();setPadding(dp(14),dp(16),dp(14),dp(16)) },LinearLayout.LayoutParams(0,dp(78),1f).apply { marginEnd=dp(6) })
        row.addView(text("▦  CALENDAR\nOpen calendar",13f).apply { background=glass();setPadding(dp(14),dp(16),dp(14),dp(16));isClickable=true;setOnClickListener { runCatching { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)) } } },LinearLayout.LayoutParams(0,dp(78),1f).apply { marginStart=dp(6) })
        body.addView(row)
        body.addView(text("QUICK NOTES",10f,Color.WHITE,true),LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(20);bottomMargin=dp(8) })
        body.addView(EditText(this).apply {
            hint="Write a thought or reminder…";setText(prefs.getString("home_note","")?: "");setTextColor(Color.WHITE);setHintTextColor(Color.argb(170,255,255,255));textSize=13f;minLines=2;maxLines=4;background=glass();setPadding(dp(14),dp(12),dp(14),dp(12))
            addTextChangedListener(object:android.text.TextWatcher{override fun beforeTextChanged(s:CharSequence?,st:Int,c:Int,a:Int){};override fun onTextChanged(s:CharSequence?,st:Int,b:Int,c:Int){prefs.edit().putString("home_note",s.toString()).apply()};override fun afterTextChanged(e:android.text.Editable?) {}})
        },LinearLayout.LayoutParams(-1,-2))
        body.addView(text("RECENTLY OPENED",10f,Color.WHITE,true),LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(20);bottomMargin=dp(8) })
        val recent=tabs.indices.filter { it!=current&&tabHome.getOrNull(it)!=true }.takeLast(3).reversed()
        if(recent.isEmpty()) body.addView(text("Your recent websites will appear here.",12f,Color.argb(200,255,255,255)))
        recent.forEach { index -> body.addView(text(tabs[index].title?:tabs[index].url?: "Website",13f).apply { background=glass();setPadding(dp(14),dp(13),dp(14),dp(13));isClickable=true;setOnClickListener { current=index;showActive() } },LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(7) }) }
        scroll.addView(body)
        val homeFrame=FrameLayout(this)
        homeFrame.addView(scroll,FrameLayout.LayoutParams(-1,-1))
        homeFrame.addView(HomeParticleLayer(this),FrameLayout.LayoutParams(-1,-1))
        return homeFrame
    }

    private inner class HomeParticleLayer(context: Context) : View(context) {
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        private val count=34
        private val x=FloatArray(count) { i -> ((i*37+13)%101)/100f }
        private val y=FloatArray(count) { i -> ((i*61+7)%103)/103f }
        private val radius=FloatArray(count) { i -> dp(2).toFloat() + (i%5)*dp(1).toFloat() }
        private val speed=FloatArray(count) { i -> 0.004f + (i%6)*0.00115f }
        private val phase=FloatArray(count) { i -> i*0.83f }
        private val shades=intArrayOf(
            Color.rgb(68,75,92), Color.rgb(83,87,111),
            Color.rgb(55,61,76), Color.rgb(68,65,99)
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
                paint.alpha=if(i%4==0) 88 else 58
                canvas.drawCircle(px,py,radius[i],paint)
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
        .workspace{margin-top:23px;padding:16px;border-radius:17px;background:linear-gradient(130deg,${ac}30,${ac}08);border:1px solid ${ac}55}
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
        <div class="workspace"><b>▣  $activeWorkspace workspace</b><p>Tap the workspace chip above to switch between separate account sessions.</p></div>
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
            val credential = EditText(this).apply {
                hint = if (policy.passwordMode) "Enter password" else "Enter " + policy.pinDigits + "-digit PIN"
                inputType = if (policy.passwordMode) android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                    else android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
                setTextColor(fg); setPadding(dp(20), dp(12), dp(20), dp(12))
            }
            AlertDialog.Builder(this).setTitle(title)
                .setMessage(if (policy.passwordMode) "Enter your password to continue." else "Enter your PIN to continue.")
                .setView(credential).setPositiveButton("Unlock") { _, _ ->
                    when (branchGuard.verifyCredential(scope, credential.text.toString())) {
                        is BranchGuardStore.VerifyResult.Success -> onUnlocked()
                        is BranchGuardStore.VerifyResult.LockedOut -> Toast.makeText(this, "Too many attempts. Try again later.", Toast.LENGTH_LONG).show()
                        else -> Toast.makeText(this, "Incorrect password or PIN", Toast.LENGTH_SHORT).show()
                    }
                }.setNegativeButton("Cancel", null).show()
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
                        }.onSuccess { Toast.makeText(this, successMessage, Toast.LENGTH_SHORT).show(); afterSave() }
                            .onFailure { Toast.makeText(this, "Could not save protection", Toast.LENGTH_LONG).show() }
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
        web.stopLoading(); (web.parent as? ViewGroup)?.removeView(web); web.destroy()
        tabs.removeAt(index); tabPrivate.removeAt(index); tabHome.removeAt(index); tabGuardIds.removeAt(index)
        if (tabs.isEmpty()) addTab("ezflexz://home") else {
            current = when { current > index -> current - 1; current == index -> (index - 1).coerceAtLeast(0); else -> current }
            showActive(); updateTabCount()
        }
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
        val panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(16), dp(20))
            setBackground(rounded(surfaceColor(), 24f))
            alpha = 0f
            translationX = -dp(28).toFloat()
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val logo = ImageView(this).apply { setImageResource(R.drawable.ic_launcher_foreground); contentDescription = "EZ Browser" }
        header.addView(logo, LinearLayout.LayoutParams(dp(42), dp(42)))
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        heading.addView(TextView(this).apply { text = "EZ Browser"; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
        heading.addView(TextView(this).apply { text = "BROWSE YOUR WAY"; textSize = 9f; letterSpacing = 1f; setTextColor(muted) })
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "×"; textSize = 25f; gravity = Gravity.CENTER; setTextColor(muted)
            setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(dp(40), dp(42)))
        panelView.addView(header)
        panelView.addView(TextView(this).apply {
            text = active()?.title?.takeIf { it.isNotBlank() } ?: active()?.url ?: "Ready for your next page"
            textSize = 11f; setTextColor(muted); maxLines = 2
            setPadding(dp(4), dp(12), dp(4), dp(18))
        })
        fun section(name: String) {
            panelView.addView(TextView(this).apply {
                text = name.uppercase(); textSize = 9f; typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 1.1f; setTextColor(muted)
                setPadding(dp(4), dp(12), 0, dp(8))
            })
        }
        fun item(title: String, subtitle: String = "", icon: Int, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(9), dp(8), dp(9))
                background = rounded(cardColor(), 14f)
                isClickable = true; isFocusable = true
                setOnClickListener { dialog.dismiss(); action() }
            }
            val iconChip = FrameLayout(this@MainActivity).apply {
                background = rounded(chipColor(), 999f)
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(icon)
                    imageTintList = android.content.res.ColorStateList.valueOf(accent)
                    contentDescription = title
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                }, FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER))
            }
            row.addView(iconChip, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(11) })
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(this).apply { text = title; textSize = 13f; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD })
            if (subtitle.isNotBlank()) labels.addView(TextView(this).apply { text = subtitle; textSize = 10f; setTextColor(muted) })
            row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            panelView.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
        val scroll = ScrollView(this).apply { isFillViewport = false; addView(panelView) }
        section("Navigation")
        item("Home", "Open your start page", R.drawable.ic_home) { openHome() }
        item("New tab", "Start a fresh tab", R.drawable.ic_add) { addTab("ezflexz://home") }
        item("Tabs & tab locks", tabs.size.toString() + " open · password, PIN or fingerprint", R.drawable.ic_tabs) { showTabs() }
        item("EZ Side Panel", "Bookmarks, downloads, notes and tools", R.drawable.ic_side_panel) { sidePanelDialog() }
        section("Tools & privacy")
        item("Branches & branch locks", activeWorkspace + " · password, PIN or fingerprint", R.drawable.ic_branch) { workspaceDialog() }
        item("Split screen", "Browse two pages", R.drawable.ic_split) { configureSplitView() }
        item("Desktop site", "Request desktop layout · " + (if (isDesktop) "On" else "Off"), R.drawable.ic_visibility) { setDesktopMode(!isDesktop) }
        item("New private tab", "Open a private browsing tab", R.drawable.ic_shield) { addTab(homePage, true) }
        item("Find in page", "Search within this website", R.drawable.ic_search) { findOnPage() }
        item("Share page", "Share the current website", R.drawable.ic_share) {
            active()?.url?.let { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, it), "Share page")) }
        }
        item("Privacy & data", "Manage browsing data", R.drawable.ic_shield) { privacyDialog() }
        item("Settings", "Appearance, search and browser controls", R.drawable.ic_settings) { settingsDialog() }
        item("Hide browser bars", "Keep hidden until you explicitly restore them", R.drawable.ic_visibility_off) { setChromeVisible(false, userInitiated = true) }
        dialog.setContentView(scroll)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((resources.displayMetrics.widthPixels * 0.86f).toInt(), -1)
            setGravity(Gravity.START)
            setDimAmount(0.38f)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.86f).toInt(), -1)
        panelView.animate().alpha(1f).translationX(0f).setDuration(210).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    private fun sidePanelDialog() {
        val dialog = AlertDialog.Builder(this).create()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            setBackgroundColor(background())
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "EZ Side Panel"; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; setTextColor(textColor())
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        header.addView(TextView(this).apply {
            text = "×"; textSize = 26f; gravity = Gravity.CENTER; setTextColor(muted)
            setOnClickListener { dialog.dismiss() }
        })
        content.addView(header)
        content.addView(TextView(this).apply {
            text = active()?.title?.takeIf { it.isNotBlank() } ?: active()?.url ?: "EZ Browser"
            textSize = 12f; setTextColor(muted); maxLines = 2; setPadding(0, dp(4), 0, dp(16))
        })
        fun addItem(icon: String, title: String, detail: String, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(12), dp(8), dp(12)); background = rounded(panel(), 13f)
            }
            row.addView(TextView(this).apply {
                text = icon; textSize = 19f; setTextColor(accent); gravity = Gravity.CENTER; width = dp(38)
            })
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(this).apply { text = title; textSize = 13f; setTextColor(textColor()) })
            labels.addView(TextView(this).apply { text = detail; textSize = 10f; setTextColor(muted) })
            row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            row.setOnClickListener { dialog.dismiss(); action() }
            content.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        content.addView(TextView(this).apply {
            text = "YOUR LIBRARY"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(muted); setPadding(dp(4), dp(12), 0, dp(8))
        })
        addItem("▣", "Bookmarks", "Saved websites") { showSaved("bookmarks", "Bookmarks") }
        addItem("◷", "History", "Recently visited websites") { showSaved("history", "History") }
        addItem("⇩", "Downloads", "Download progress and files") { downloadsDialog() }
        content.addView(TextView(this).apply {
            text = "QUICK NOTES"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(muted); setPadding(dp(4), dp(12), 0, dp(8))
        })
        addItem("▤", "Quick notes", "Notes saved on this device") {
            val note = EditText(this).apply {
                setText(prefs.getString("quick_note", "") ?: "")
                hint = "Write a note"; setTextColor(textColor()); minLines = 4; gravity = Gravity.TOP
            }
            AlertDialog.Builder(this).setTitle("Quick notes").setView(note)
                .setPositiveButton("Save") { _, _ -> prefs.edit().putString("quick_note", note.text.toString()).apply() }
                .setNegativeButton("Cancel", null).show()
        }
        val scroll = ScrollView(this).apply { addView(content) }
        dialog.setView(scroll)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((resources.displayMetrics.widthPixels * 0.88f).toInt(), -1)
            setGravity(Gravity.END)
            setDimAmount(0.42f)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        content.translationX = dp(24).toFloat()
        content.alpha = 0f
        content.animate().translationX(0f).alpha(1f).setDuration(190)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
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
        showProfileSelectionScreen()
    }

    private fun workspaceDialog() {
        showBranchManagementScreen()
    }

    private fun showProfileIsolationMessage() {
        AlertDialog.Builder(this).setTitle("Separate branch sessions unavailable")
            .setMessage("This Android System WebView does not support multi-profile sessions. Update Android System WebView or Chrome to enable separate website logins. Branch lock settings remain available.")
            .setPositiveButton("OK", null).show()
    }

    private fun switchWorkspace(name: String) {
        if (!name.equals("Personal", true) && !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            showProfileIsolationMessage()
            return
        }
        val scope = scopedBranch(name)
        fun openBranch() {
            activeWorkspace = name
            prefs.edit().putString("workspace_active", name).apply()
            addTab(homePage)
        }
        if (!branchGuard.isProtected(scope)) { openBranch(); return }
        unlockProtectedScope(scope, "Unlock branch · " + name) { openBranch() }
    }

    private fun configureBranchProtection(name: String) {
        val scope = scopedBranch(name)
        fun configure() {
            configureProtection(scope, "Protect branch · " + name, "Branch protection saved") {
                if (activeWorkspace.equals(name, true) && !name.equals("Personal", true)) {
                    activeWorkspace = "Personal"
                    prefs.edit().putString("workspace_active", activeWorkspace).apply()
                    addTab(homePage)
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
                    prefs.edit().putStringSet("workspaces", names).putString("workspace_active", name).apply()
                    activeWorkspace = name; addTab(homePage)
                }
            }.setNegativeButton("Cancel", null).show()
    }


    private fun openWorkspaceDashboard(name: String) {
        if (!name.equals("Personal", true) && !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            showProfileIsolationMessage()
            return
        }
        fun open() {
            activeWorkspace = name
            prefs.edit().putString("workspace_active", name).apply()
            addTab("ezflexz://home")
            workspaceDashboard(name)
        }
        val scope = scopedBranch(name)
        if (!branchGuard.isProtected(scope)) open()
        else unlockProtectedScope(scope, "Unlock workspace · " + name) { open() }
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
            background = rounded(Color.parseColor("#172640"), 15f)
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
        fun open() {
            activeWorkspace = name
            prefs.edit().putString("workspace_active", name).apply()
            addTab(url)
        }
        val scope = scopedBranch(name)
        if (!branchGuard.isProtected(scope)) open()
        else unlockProtectedScope(scope, "Unlock workspace · " + name) { open() }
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

        val appearance = group("Appearance", "Premium blue colour systems for the entire browser interface.")
        val paletteKeys = arrayOf("midnight", "cobalt", "ocean", "arctic", "royal")
        val paletteNames = arrayOf("Midnight Blue", "Cobalt Night", "Ocean Depth", "Arctic Blue", "Royal Blue")
        val currentPalette = prefs.getString("theme_preset", "midnight") ?: "midnight"
        row(appearance, "Browser colour theme", "Coordinated backgrounds, cards, controls and accents",
            paletteFor(currentPalette).name) {
            AlertDialog.Builder(this).setTitle("Choose a premium blue theme")
                .setSingleChoiceItems(paletteNames, paletteKeys.indexOf(currentPalette).coerceAtLeast(0)) { d, n ->
                    val chosen = paletteFor(paletteKeys[n])
                    prefs.edit().putString("theme_preset", paletteKeys[n]).putInt("accent", chosen.accent).putBoolean("dark", true).apply()
                    accent = chosen.accent
                    d.dismiss(); dialog.dismiss(); recreate()
                }.setNegativeButton("Cancel", null).show()
        }
        row(appearance, "AMOLED black", "Use pure black surfaces with the selected blue accents", if (prefs.getBoolean("amoled", false)) "On" else "Off") {
            prefs.edit().putBoolean("amoled", !prefs.getBoolean("amoled", false)).apply()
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

        val controls = group("Controls", "Fine-tune how EZ Browser responds.")
        row(controls, "Haptic feedback", "Touch feedback preference", if (prefs.getBoolean("haptics", true)) "On" else "Off") {
            val enabled = !prefs.getBoolean("haptics", true)
            prefs.edit().putBoolean("haptics", enabled).apply()
            dialog.dismiss(); settingsDialog()
        }

        val privacy = group("Privacy & data", "Review stored browsing data and privacy options.")
        row(privacy, "Permissions", "Website camera and microphone requests", "Manage") {
            dialog.dismiss()
            AlertDialog.Builder(this).setTitle("Website permissions")
                .setMessage("Camera and microphone access is requested by websites when needed. Android will ask you to allow or deny each request.")
                .setPositiveButton("OK", null).show()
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
                1 -> { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush(); Toast.makeText(this,"Cookies cleared",Toast.LENGTH_SHORT).show() }
                2 -> { tabs.forEach { it.clearCache(true) }; Toast.makeText(this,"Cache cleared",Toast.LENGTH_SHORT).show() }
                3 -> addTab(homePage,true)
            }
        }.show()
    }

    private fun handleSystemBack() {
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
        (tabs.toList() + allProfileTabs).distinct().forEach { web ->
            try { web.stopLoading() } catch (_: Exception) { }
            try { web.destroy() } catch (_: Exception) { }
        }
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

