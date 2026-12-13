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
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Animatable
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.view.ViewGroup
import android.os.Build
import android.view.WindowInsets
import android.window.OnBackInvokedCallback
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.core.content.ContextCompat
import java.util.UUID

private data class HomeParticle(val x: Float, val y: Float, val radius: Float, val speed: Float, val alpha: Int)

class MainActivity : androidx.fragment.app.FragmentActivity() {
    // Semantic theme tokens: all native browser surfaces derive from one light/dark palette.
    private val fg: Int get() = if (isDark) Color.WHITE else Color.BLACK
    private val muted: Int get() = if (isDark) Color.parseColor("#A6A6A6") else Color.parseColor("#777777")
    private fun surfaceCard(): Int = if (isDark) Color.parseColor("#151515") else Color.WHITE
    private fun surfaceRaised(): Int = if (isDark) Color.parseColor("#202020") else Color.parseColor("#FFFFFF")
    private fun surfaceChip(): Int = if (isDark) Color.parseColor("#303030") else Color.parseColor("#EAEAEA")
    private fun surfaceIcon(): Int = if (isDark) Color.WHITE else Color.BLACK
    private fun surfaceHeader(): Int = if (isDark) Color.BLACK else Color.WHITE
    private fun surfaceToolbar(): Int = if (isDark) Color.parseColor("#171717") else Color.WHITE
    private fun surfaceSubtle(): Int = if (isDark) Color.parseColor("#292929") else Color.parseColor("#F0F0F0")
    private fun surfaceActive(): Int = if (isDark) Color.parseColor("#383838") else Color.parseColor("#E5E5E5")
    private lateinit var address: EditText
    private lateinit var addressBarContainer: LinearLayout
    private lateinit var host: FrameLayout
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var root: LinearLayout
    private lateinit var top: LinearLayout
    private lateinit var bottom: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var brandRow: LinearLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var chromeReveal: TextView
    private var pageErrorOverlay: View? = null
    private val tabs = mutableListOf<WebView>()
    private val tabPrivate = mutableListOf<Boolean>()
    private val tabHome = mutableListOf<Boolean>()
    private val tabGuardIds = mutableListOf<String>()
    // Preserve the owning branch for every tab; branch locks must cover existing tabs too.
    private val tabWorkspaces = mutableListOf<String>()
    private lateinit var branchGuard: BranchGuardStore
    private val securityExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val securityHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var current = 0
    private var lastRenderedTabIndex = -1
    private var pageProgress = 0
    private var systemGestureBottomInset = 0
    private var homePage = "https://www.google.com"
    private var searchEngine = "Google"
    private var isDesktop = false
    private var isDark = true
    private var accent = Color.rgb(43, 59, 255)
    private var activeWorkspace = "Default"
    private var chromeVisible = true
    private var splitMode = false
    private var splitFirst = 0
    private var splitSecond = 1
    private var backCallback: OnBackInvokedCallback? = null
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingWebPermission: PermissionRequest? = null
    private var pendingGeoOrigin: String? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var fullscreenCustomView: View? = null
    private var fullscreenCustomViewCallback: WebChromeClient.CustomViewCallback? = null
    private val fileChooserRequestCode = 502
    private val webPermissionRequestCode = 501
    private val geoPermissionRequestCode = 503

    private fun background(): Int = if (isDark) Color.BLACK else Color.parseColor("#F7F7F7")
    private fun panel(): Int = if (isDark) Color.parseColor("#111111") else Color.WHITE
    private fun textColor(): Int = fg

    private fun showBrandSplash(requestNotificationPermission: Boolean = true) {
        val splashBg = if (isDark) Color.rgb(18, 22, 58) else Color.WHITE
        val splashFg = if (isDark) Color.WHITE else Color.rgb(18, 22, 58)
        val overlay = FrameLayout(this).apply { setBackgroundColor(splashBg); isClickable = true }
        val splashBrand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val mark = ImageView(this@MainActivity).apply {
                setImageResource(if (isDark) R.drawable.avd_ez_browser_splash_dark else R.drawable.avd_ez_browser_splash)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "EZ Browser logo"
            }
            addView(mark, LinearLayout.LayoutParams(dp(116), dp(116)))
            (mark.drawable as? Animatable)?.start()
            addView(TextView(this@MainActivity).apply {
                text = "EZ Browser"; textSize = 27f; typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL)
                setTextColor(splashFg); gravity = Gravity.CENTER; setPadding(0, dp(15), 0, dp(5))
                letterSpacing = -.025f
            })
            addView(TextView(this@MainActivity).apply {
                text = "Browse beyond."; textSize = 12f; letterSpacing = .08f
                setTextColor(if (isDark) Color.rgb(190, 195, 220) else Color.rgb(100, 105, 130)); gravity = Gravity.CENTER
            })
        }
        overlay.addView(splashBrand, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        val credit = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(TextView(this@MainActivity).apply {
                text = "From "; textSize = 12f; setTextColor(if (isDark) Color.rgb(170, 175, 200) else Color.rgb(130, 130, 140))
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            })
            addView(TextView(this@MainActivity).apply {
                text = "EZflexz"; textSize = 12f; setTextColor(if (isDark) Color.rgb(210, 213, 230) else Color.rgb(90, 90, 105))
                typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL)
            })
        }
        overlay.addView(credit, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(34) + systemGestureBottomInset
        })
        host.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        val animationDuration = 1200L
        securityHandler.postDelayed({
            overlay.animate().alpha(0f).setDuration(100).withEndAction {
                (overlay.parent as? ViewGroup)?.removeView(overlay)
                if (requestNotificationPermission) requestPostNotificationsAfterSplash()
            }.start()
        }, animationDuration)
    }

    private fun showPermissionSettingsDialog(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Open settings") { _, _ ->
                startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + packageName)))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.createNotificationChannel(android.app.NotificationChannel(
            "downloads", "Downloads", android.app.NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "Download completion updates from EZ Browser" })
        manager.createNotificationChannel(android.app.NotificationChannel(
            "general", "General", android.app.NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "Important updates from EZ Browser" })
    }

    private fun requestPostNotificationsAfterSplash() {
        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        if (prefs.getBoolean("notification_permission_dismissed", false)) return
        val systemAsked = prefs.getBoolean("notification_permission_system_asked", false)
        if (systemAsked && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            AlertDialog.Builder(this)
                .setTitle("Notifications are off")
                .setMessage("You can enable EZ Browser notifications in Android settings to receive download updates.")
                .setPositiveButton("Open settings") { _, _ ->
                    startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
                }
                .setNegativeButton("Not now", null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Allow download notifications?")
            .setMessage("EZ Browser can notify you when a download finishes. You can change this anytime in Android settings.")
            .setPositiveButton("Continue") { _, _ ->
                prefs.edit().putBoolean("notification_permission_system_asked", true).apply()
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 701)
            }
            .setNegativeButton("Not now") { _, _ ->
                prefs.edit().putBoolean("notification_permission_dismissed", true).apply()
            }
            .show()
    }

    private fun aboutDialog() {
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(24), dp(22), dp(18)); setBackgroundColor(background())
        }
        page.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_browser_mark); scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "EZ Browser"
        }, LinearLayout.LayoutParams(dp(64), dp(64)))
        page.addView(TextView(this).apply {
            text = "EZ Browser"; textSize = 22f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(fg); setPadding(0, dp(10), 0, dp(4))
        })
        page.addView(TextView(this).apply { text = "Fast · Private · Your Web"; textSize = 12f; setTextColor(muted) })
        page.addView(TextView(this).apply {
            text = "Version 1.2.0"; textSize = 11f; setTextColor(muted)
            setPadding(0, dp(8), 0, dp(18))
        })
        page.addView(TextView(this).apply {
            text = "DONE"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(fg); setPadding(dp(20), dp(12), dp(20), dp(12))
            background = rippleSurface(surfaceRaised(), 999f); setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(-1, -2))
        dialog.setContentView(page); dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((resources.displayMetrics.widthPixels * .82f).toInt(), -2)
            setGravity(Gravity.CENTER)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val savedDarkMode = applicationContext
            .getSharedPreferences("ezflexz_browser", Context.MODE_PRIVATE)
            .getBoolean("dark", true)
        setTheme(if (savedDarkMode) R.style.EZBrowserStartingThemeDark else R.style.EZBrowserStartingTheme)
        installSplashScreen()
        setTheme(if (savedDarkMode) R.style.EZflexzTheme else R.style.EZflexzLightTheme)
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("ezflexz_browser", Context.MODE_PRIVATE)
        createNotificationChannels()
        branchGuard = BranchGuardStore(this)
        isDark = prefs.getBoolean("dark", true)
        accent = Color.rgb(43, 59, 255)
        isDesktop = prefs.getBoolean("desktop", false)
        searchEngine = prefs.getString("engine", "Google") ?: "Google"
        homePage = prefs.getString("home", "https://www.google.com") ?: "https://www.google.com"
        val restoredWorkspace = (prefs.getString("workspace_active", "Personal") ?: "Personal").let { if (it == "Default") "Personal" else it }
        // Every branch, including Personal, must be unlocked before its tabs are restored.
        val needsBranchUnlock = branchGuard.isProtected("branch:" + restoredWorkspace)
        val fallbackWorkspace = if (needsBranchUnlock) {
            workspaceNames().firstOrNull { !it.equals(restoredWorkspace, true) && !branchGuard.isProtected("branch:" + it) } ?: "Open"
        } else restoredWorkspace
        if (fallbackWorkspace == "Open") prefs.edit().putStringSet("workspaces", workspaceNames().apply { add("Open") }).apply()
        activeWorkspace = fallbackWorkspace
        prefs.edit().putString("workspace_active", activeWorkspace).apply()
        window.statusBarColor = background()
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (isDark) 0 else
                (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
        }
        buildUi()
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = OnBackInvokedCallback { handleSystemBack() }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(0, backCallback!!)
        }
        addTab("ezflexz://home")
        showBrandSplash(requestNotificationPermission = !needsBranchUnlock)
        if (needsBranchUnlock) {
            unlockProtectedScope("branch:" + restoredWorkspace, "Unlock branch · " + restoredWorkspace) {
                activeWorkspace = restoredWorkspace
                prefs.edit().putString("workspace_active", restoredWorkspace).apply()
                addTab(homePage)
                requestPostNotificationsAfterSplash()
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // One consistent rounded language across the entire browser UI.
    // Small controls become soft capsules/circles; cards keep generous rounded corners.
    private fun rounded(color: Int, radius: Float = 24f): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(maxOf(22, radius.toInt())).toFloat() }
    private fun rippleSurface(color: Int, radius: Float = 20f): android.graphics.drawable.Drawable =
        android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(if (isDark) Color.argb(36, 255, 255, 255) else Color.argb(28, 36, 95, 196)),
            rounded(color, radius),
            null
        )

    private fun buildUi() {
        root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(background()) }
        // Respect status bar, gesture/3-button navigation, display cutouts and the keyboard.
        // Insets are applied once to the app root so controls never sit beneath system UI.
        root.clipToPadding = false
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                systemGestureBottomInset = insets.getInsets(WindowInsets.Type.systemGestures()).bottom
                view.setPadding(bars.left, bars.top, bars.right, ime.bottom)
                updateFloatingNavigationDock()
                tabs.forEach { web -> web.setPadding(0, 0, 0, dp(74) + systemGestureBottomInset) }
            } else {
                systemGestureBottomInset = insets.systemWindowInsetBottom
                view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, 0)
                updateFloatingNavigationDock()
                tabs.forEach { web -> web.setPadding(0, 0, 0, dp(74) + systemGestureBottomInset) }
            }
            insets
        }
        top = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(14),dp(6),dp(14),dp(5)); setBackgroundColor(background()) }
        brandRow = LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
            setPadding(2, 2, 2, 5)
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_browser_mark)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "EZ Browser official logo"
            background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            elevation = 0f
        }
        brandRow.addView(logo,LinearLayout.LayoutParams(dp(40),dp(40)))
        val info=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(11),0,0,0) }
        titleText=TextView(this).apply { text="EZ Browser"; textSize=17f; setTextColor(textColor()); typeface=Typeface.DEFAULT_BOLD; maxLines=1; isSingleLine=true; ellipsize=android.text.TextUtils.TruncateAt.END; includeFontPadding=false }
        info.addView(titleText)
        info.addView(TextView(this).apply { text="FAST  ·  PRIVATE  ·  YOUR WEB"; textSize=9f; setTextColor(muted); letterSpacing=.1f })
        brandRow.addView(info,LinearLayout.LayoutParams(0,-2,1f))
        val hideChrome = ImageView(this).apply {
            setImageResource(R.drawable.ic_visibility_off)
            imageTintList = android.content.res.ColorStateList.valueOf(muted)
            contentDescription = "Hide browser bars"
            isClickable = true; isFocusable = true
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = rounded(surfaceSubtle(), 999f)
            setOnClickListener { setChromeVisible(false) }
        }
        // The hide/show control belongs to the address toolbar, which remains available on web pages.
        brandRow.addView(TextView(this).apply { text="◉  "+activeWorkspace; textSize=12f; setTextColor(muted); maxWidth=dp(124); maxLines=1; ellipsize=android.text.TextUtils.TruncateAt.END; gravity=Gravity.CENTER; setPadding(dp(11),dp(8),dp(11),dp(8)); background=rounded(surfaceToolbar(),999f); minHeight=dp(40); minWidth=dp(64); setOnClickListener{workspaceDialog()} })
        addressBarContainer=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(10),0,dp(6),0); background=rounded(surfaceToolbar(),15f)
            contentDescription = "Search or enter a website address"
        }
        addressBarContainer.addView(FrameLayout(this).apply {
            background = rounded(surfaceSubtle(), 999f)
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_search)
                imageTintList = android.content.res.ColorStateList.valueOf(muted)
                contentDescription = "Search"
            }, FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(34), dp(34)))
        address=EditText(this).apply { hint="Search or enter website";setHintTextColor(muted);setTextColor(textColor());textSize=14f;isSingleLine=true;imeOptions=EditorInfo.IME_ACTION_GO;setPadding(dp(6),0,dp(4),0);background=null }
        address.setOnEditorActionListener{_,act,_->if(act==EditorInfo.IME_ACTION_GO||act==EditorInfo.IME_ACTION_DONE){navigate(address.text.toString());true}else false}
        address.minHeight=dp(48)
        addressBarContainer.addView(address,LinearLayout.LayoutParams(0,dp(46),1f))
        addressBarContainer.addView(FrameLayout(this).apply {
            background = rounded(surfaceSubtle(), 999f)
            isClickable = true; isFocusable = true
            contentDescription = "Reload page"
            setOnClickListener { active()?.reload() }
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_refresh)
                imageTintList = android.content.res.ColorStateList.valueOf(accent)
            }, FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(4) })
        addressBarContainer.addView(hideChrome, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginStart = dp(2) })
        val bp=LinearLayout.LayoutParams(-1,dp(48));bp.topMargin=dp(2);top.addView(addressBarContainer,bp)
        top.addView(brandRow)
        progressBar=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{max=100;progress=0;progressTintList=android.content.res.ColorStateList.valueOf(accent)}
        top.addView(progressBar,LinearLayout.LayoutParams(-1,dp(2)));root.addView(top)
        host=FrameLayout(this);root.addView(host,LinearLayout.LayoutParams(-1,0,1f))
        chromeReveal = TextView(this).apply {
            text = "⌃  SHOW BARS"
            textSize = 11f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(fg); gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = rounded(if (isDark) Color.parseColor("#E6101729") else Color.argb(238,255,255,255), 999f)
            elevation = dp(14).toFloat()
            contentDescription = "Show browser bars"
            visibility = View.GONE
            setOnClickListener { setChromeVisible(true) }
        }
        host.addView(chromeReveal, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(12); marginEnd = dp(12)
        })
        chromeReveal.bringToFront()
        bottom=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER
            setPadding(dp(5),dp(5),dp(5),dp(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#141416"))
                cornerRadius = dp(36).toFloat()
                setStroke(maxOf(1, (resources.displayMetrics.density * 0.5f).toInt()), Color.parseColor("#2C2C30"))
            }
            elevation=dp(18).toFloat(); clipToOutline=true
        }
        fun nav(g:String,t:String,fn:()->Unit) {
            val iconRes=when(t) {
                "Back"->R.drawable.ic_back; "Forward"->R.drawable.ic_forward
                "Home"->R.drawable.ic_home; "New tab"->R.drawable.ic_add
                "Tabs"->R.drawable.ic_tabs; "Side panel"->R.drawable.ic_side_panel
                else->R.drawable.ic_menu
            }
            val selected=t=="Home" && tabHome.getOrNull(current)==true
            val v=FrameLayout(this).apply {
                minimumHeight=dp(46); minimumWidth=dp(40); isClickable=true; isFocusable=true
                contentDescription=if(t=="Tabs") "Tabs, ${tabs.size}" else t
                background=rounded(Color.TRANSPARENT,999f)
                setOnClickListener {
                    if(prefs.getBoolean("haptics",true)) performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                    animate().scaleX(.92f).scaleY(.92f).setDuration(55).withEndAction { animate().scaleX(1f).scaleY(1f).setDuration(100).start() }.start()
                    fn()
                }
            }
            val holder=FrameLayout(this).apply {
                background=rounded(if(selected) surfaceActive() else Color.TRANSPARENT,999f)
                elevation=if(selected) dp(3).toFloat() else 0f
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(iconRes)
                    imageTintList=android.content.res.ColorStateList.valueOf(if(selected) fg else muted)
                    scaleType=ImageView.ScaleType.CENTER_INSIDE
                    importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER))
            }
            v.addView(holder,FrameLayout.LayoutParams(dp(42),dp(42),Gravity.CENTER))
            v.tag=t
            v.setOnLongClickListener { dragged ->
                val clip=ClipData.newPlainText("EZ Browser navigation item",t)
                if(Build.VERSION.SDK_INT>=24) dragged.startDragAndDrop(clip,View.DragShadowBuilder(dragged),t,0)
                else @Suppress("DEPRECATION") dragged.startDrag(clip,View.DragShadowBuilder(dragged),t,0)
                Toast.makeText(this,"Drag to rearrange navigation",Toast.LENGTH_SHORT).show(); true
            }
            bottom.addView(v,LinearLayout.LayoutParams(0,dp(48),1f))
        }
        nav("‹","Back"){active()?.let{if(it.canGoBack())it.goBack()}}
        nav("›","Forward"){active()?.let{if(it.canGoForward())it.goForward()}}
        nav("⌂","Home"){openHome()}
        nav("+","New tab"){addTab("ezflexz://home")}
        nav("▢","Tabs"){showTabs()}
        nav("▤","Side panel"){sidePanelDialog()}
        nav("⋯","Menu"){menu()}
        applySavedNavigationOrder()
        bottom.setOnDragListener { _, event ->
            when (event.action) {
                android.view.DragEvent.ACTION_DROP -> {
                    val source = event.localState as? String
                    val target = bottom.childrenTagAt(event.x)
                    if (source != null && target != null && source != target) {
                        val from = (0 until bottom.childCount).firstOrNull { bottom.getChildAt(it).tag == source }
                        val to = (0 until bottom.childCount).firstOrNull { bottom.getChildAt(it).tag == target }
                        if (from != null && to != null) {
                            val moving = bottom.getChildAt(from)
                            bottom.removeViewAt(from)
                            bottom.addView(moving, to)
                            saveNavigationOrder()
                        }
                    }
                    true
                }
                else -> true
            }
        }
        setContentView(root)
        attachFloatingNavigationDock()
        top.setOnClickListener { setChromeVisible(true) }
        // Touches outside the pill pass through to the WebView.
    }

    private fun applySavedNavigationOrder() {
        val order = (prefs.getString("navigation_order", "") ?: "").split("|").filter { it.isNotBlank() }
        if (order.isEmpty()) return
        val views = (0 until bottom.childCount).map { bottom.getChildAt(it) }
        val sorted = views.sortedBy { view ->
            val index = order.indexOf(view.tag as? String)
            if (index < 0) Int.MAX_VALUE else index
        }
        bottom.removeAllViews()
        sorted.forEach { bottom.addView(it, LinearLayout.LayoutParams(0, dp(58), 1f)) }
    }

    private fun saveNavigationOrder() {
        val order = (0 until bottom.childCount).mapNotNull { bottom.getChildAt(it).tag as? String }
        prefs.edit().putString("navigation_order", order.joinToString("|")).apply()
    }

    private fun ViewGroup.childrenTagAt(x: Float): String? {
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (x >= child.left && x <= child.right) return child.tag as? String
        }
        return null
    }

    private fun attachChromeReveal() {
        if (!::chromeReveal.isInitialized) return
        (chromeReveal.parent as? ViewGroup)?.removeView(chromeReveal)
        host.addView(chromeReveal, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(12); marginEnd = dp(12)
        })
        chromeReveal.bringToFront()
        chromeReveal.visibility = if (chromeVisible) View.GONE else View.VISIBLE
        attachFloatingNavigationDock()
    }

    private fun attachFloatingNavigationDock() {
        if (!::host.isInitialized || !::bottom.isInitialized) return
        (bottom.parent as? ViewGroup)?.removeView(bottom)
        bottom.isClickable = true
        bottom.isFocusable = true
        host.addView(bottom, FrameLayout.LayoutParams(-1, dp(60), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            leftMargin = dp(12)
            rightMargin = dp(12)
            bottomMargin = dp(14) + systemGestureBottomInset
        })
        bottom.bringToFront()
        bottom.visibility = if (chromeVisible) View.VISIBLE else View.GONE
    }

    private fun updateFloatingNavigationDock() {
        if (!::bottom.isInitialized || bottom.parent !== host) return
        val lp = bottom.layoutParams as? FrameLayout.LayoutParams ?: return
        lp.bottomMargin = dp(14) + systemGestureBottomInset
        bottom.layoutParams = lp
    }

    private fun active(): WebView? = tabs.getOrNull(current)

    private fun clearPageError() {
        pageErrorOverlay?.let { (it.parent as? ViewGroup)?.removeView(it) }
        pageErrorOverlay = null
    }

    private fun showPageError(description: String?) {
        if (!::host.isInitialized) return
        clearPageError()
        val connected = runCatching {
            val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            @Suppress("DEPRECATION")
            manager.activeNetworkInfo?.isConnected == true
        }.getOrDefault(false)
        val offline = !connected
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(36))
            setBackgroundColor(background())
        }
        panel.addView(TextView(this).apply {
            text = if (offline) "⌁" else "!"
            textSize = 42f
            gravity = Gravity.CENTER
            setTextColor(accent)
        })
        panel.addView(TextView(this).apply {
            text = if (offline) "You’re offline" else "This page couldn’t load"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(fg)
            setPadding(0, dp(14), 0, dp(8))
        })
        panel.addView(TextView(this).apply {
            text = if (offline) "Check your internet connection, then try again." else
                (description?.takeIf { it.isNotBlank() } ?: "The website did not respond. Check the address and try again.")
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(muted)
            setPadding(0, 0, 0, dp(18))
        })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun action(label: String, run: () -> Unit) {
            actions.addView(TextView(this).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (label == "Try again") Color.WHITE else fg)
                background = rounded(if (label == "Try again") accent else surfaceChip(), 999f)
                setPadding(dp(18), dp(12), dp(18), dp(12))
                setOnClickListener { clearPageError(); run() }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
        action("Try again") { active()?.reload() }
        action("Go home") { openHome() }
        panel.addView(actions)
        pageErrorOverlay = panel
        host.addView(panel, FrameLayout.LayoutParams(-1, -1))
    }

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
        // Branch PIN protection works independently of WebView profile isolation.
        val web = WebView(this)
        if (!incognito && !activeWorkspace.equals("Personal", true)) {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                try { WebViewCompat.setProfile(web, profileId(activeWorkspace)) }
                catch (_: Exception) { Toast.makeText(this, "Branch PIN is active, but website sessions could not be isolated.", Toast.LENGTH_LONG).show() }
            } else {
                Toast.makeText(this, "Branch PIN protection works, but website sessions are shared on this Android WebView version.", Toast.LENGTH_LONG).show()
            }
        }
        web.setBackgroundColor(background())
        web.setPadding(0, 0, 0, dp(74) + systemGestureBottomInset)
        web.clipToPadding = false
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
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                if (view == active()) {
                    clearPageError()
                    address.setText(if (url?.startsWith("data:") == true) "" else url ?: "")
                    progressBar.progress = 5
                }
            }
            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (view == active() && request?.isForMainFrame == true) {
                    progressBar.progress = 0
                    showPageError(error?.description?.toString())
                }
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                if (view == active()) { address.setText(if(url?.startsWith("data:")==true) "" else url ?: ""); progressBar.progress=100 }
                if (view != null && url?.startsWith("http") == true) {
                    if (isDesktop) applyDesktopViewport(view)
                    applyFloatingDockClearance(view)
                }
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
            override fun onShowCustomView(view: View?, callback: WebChromeClient.CustomViewCallback?) {
                if (view == null) { callback?.onCustomViewHidden(); return }
                if (fullscreenCustomView != null) { callback?.onCustomViewHidden(); return }
                fullscreenCustomView = view
                fullscreenCustomViewCallback = callback
                (view.parent as? ViewGroup)?.removeView(view)
                setChromeVisible(false)
                root.visibility = View.GONE
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
                setContentView(view, ViewGroup.LayoutParams(-1, -1))
            }

            override fun onHideCustomView() { exitWebsiteFullscreen() }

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
                                if (androidPermissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
                                    request.grant(requested)
                                } else {
                                    val permanentlyDenied = androidPermissions.any { permission ->
                                        prefs.getBoolean("asked_$permission", false) &&
                                            !shouldShowRequestPermissionRationale(permission)
                                    }
                                    if (permanentlyDenied) {
                                        pendingWebPermission = null
                                        request.deny()
                                        showPermissionSettingsDialog(origin + " needs permission", "Enable camera or microphone access for EZ Browser in Android app settings, then retry the website action.")
                                    } else {
                                        androidPermissions.forEach { prefs.edit().putBoolean("asked_$it", true).apply() }
                                        requestPermissions(androidPermissions.toTypedArray(), webPermissionRequestCode)
                                    }
                                }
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
            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                runOnUiThread {
                    if (origin.isNullOrBlank() || callback == null) return@runOnUiThread
                    pendingGeoOrigin = origin
                    pendingGeoCallback = callback
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Location permission")
                        .setMessage("$origin wants to access your device location. Share it only with websites you trust.")
                        .setPositiveButton("Continue") { _, _ ->
                            val fine = Manifest.permission.ACCESS_FINE_LOCATION
                            val coarse = Manifest.permission.ACCESS_COARSE_LOCATION
                            if (checkSelfPermission(fine) == PackageManager.PERMISSION_GRANTED ||
                                checkSelfPermission(coarse) == PackageManager.PERMISSION_GRANTED) {
                                pendingGeoCallback?.invoke(origin, true, false)
                                pendingGeoCallback = null; pendingGeoOrigin = null
                            } else {
                                val locationPermissions = arrayOf(fine, coarse)
                                val permanentlyDenied = locationPermissions.any { permission ->
                                    prefs.getBoolean("asked_$permission", false) &&
                                        !shouldShowRequestPermissionRationale(permission)
                                }
                                if (permanentlyDenied) {
                                    pendingGeoCallback?.invoke(origin, false, false)
                                    pendingGeoCallback = null; pendingGeoOrigin = null
                                    showPermissionSettingsDialog("Location permission is off", "Enable location access for EZ Browser in Android app settings, then retry the website request.")
                                } else {
                                    locationPermissions.forEach { prefs.edit().putBoolean("asked_$it", true).apply() }
                                    requestPermissions(locationPermissions, geoPermissionRequestCode)
                                }
                            }
                        }
                        .setNegativeButton("Deny") { _, _ ->
                            pendingGeoCallback?.invoke(origin, false, false)
                            pendingGeoCallback = null; pendingGeoOrigin = null
                        }
                        .setOnCancelListener {
                            pendingGeoCallback?.invoke(origin, false, false)
                            pendingGeoCallback = null; pendingGeoOrigin = null
                        }.show()
                }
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
        tabs.add(web); tabPrivate.add(incognito); tabHome.add(url == "ezflexz://home"); tabGuardIds.add(UUID.randomUUID().toString()); tabWorkspaces.add(activeWorkspace); current = tabs.lastIndex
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
        if (requestCode == 701) {
            prefs.edit().putBoolean("notification_permission_system_asked", true).apply()
        } else if (requestCode == webPermissionRequestCode) {
            val request = pendingWebPermission ?: return
            pendingWebPermission = null
            val allGranted = grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            if (allGranted) request.grant(request.resources) else request.deny()
        } else if (requestCode == geoPermissionRequestCode) {
            val origin = pendingGeoOrigin
            val callback = pendingGeoCallback
            pendingGeoOrigin = null; pendingGeoCallback = null
            val granted = permissions.indices.any { index ->
                (permissions[index] == Manifest.permission.ACCESS_FINE_LOCATION ||
                    permissions[index] == Manifest.permission.ACCESS_COARSE_LOCATION) &&
                    grantResults.getOrNull(index) == PackageManager.PERMISSION_GRANTED
            }
            if (origin != null && callback != null) callback.invoke(origin, granted, false)
        }
    }

    private fun animateNavigationShift(view: View) {
        val direction = if (lastRenderedTabIndex < 0 || current >= lastRenderedTabIndex) 1f else -1f
        view.translationX = dp(22) * direction
        view.alpha = 0.82f
        view.animate().translationX(0f).alpha(1f).setDuration(190)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        lastRenderedTabIndex = current
    }

    private fun showActive() {
        setChromeVisible(true)
        host.removeAllViews()
        tabs.forEach { web -> (web.parent as? ViewGroup)?.removeView(web) }
        if (splitMode && tabs.size >= 2 && splitFirst in tabs.indices && splitSecond in tabs.indices && splitFirst != splitSecond) {
            brandRow.visibility = View.GONE
            val split = LinearLayout(this).apply { orientation = if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL; setBackgroundColor(background()) }
            fun pane(index: Int, weight: Float) {
                val shell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(background()) }
                val toolbar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(4), dp(8), dp(4)); background = rippleSurface(panel(), 22f) }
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
            animateNavigationShift(split)
            attachChromeReveal()
            address.setText(active()?.url ?: "")
            titleText.text = "Split view · 2 pages"
            return
        }
        if (tabHome.getOrNull(current) == true) {
            addressBarContainer.visibility = View.GONE
            progressBar.visibility = View.GONE
            brandRow.visibility = View.VISIBLE
            val home = buildNativeHome()
            host.addView(home, FrameLayout.LayoutParams(-1, -1))
            animateNavigationShift(home)
            attachChromeReveal()
            address.setText("")
            titleText.text = "EZ Browser"
        } else active()?.let {
            addressBarContainer.visibility = View.VISIBLE
            progressBar.visibility = View.VISIBLE
            brandRow.visibility = View.GONE
            host.addView(it, FrameLayout.LayoutParams(-1, -1))
            animateNavigationShift(it)
            attachChromeReveal()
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

    private fun shortcutIcon(name: String, url: String): Int {
        val key=(name+" "+url).lowercase()
        return when {
            "youtube" in key -> R.drawable.brand_youtube
            "claude" in key -> R.drawable.brand_claude
            "github" in key -> R.drawable.brand_github
            "gmail" in key || "mail.google" in key -> R.drawable.brand_gmail
            "google" in key -> R.drawable.brand_google
            "chatgpt" in key || "openai" in key -> R.drawable.brand_openai
            "drive" in key -> R.drawable.brand_drive
            "vercel" in key -> R.drawable.brand_vercel
            "netlify" in key -> R.drawable.brand_netlify
            else -> R.drawable.ic_globe
        }
    }

    /** Subtle animated ambient particles for the native Home surface. */
    private inner class HomeParticleView(context: Context) : View(context) {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val particles = (0 until 34).map { i ->
            val random = java.util.Random(4100L + i * 97L)
            HomeParticle(random.nextFloat(), random.nextFloat(), 1.1f + random.nextFloat() * 1.8f,
                .012f + random.nextFloat() * .025f, 20 + random.nextInt(35))
        }
        private var phase = 0f
        private var animator: android.animation.ValueAnimator? = null
        init { setLayerType(View.LAYER_TYPE_SOFTWARE, null) }
        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            if (animator == null) {
                animator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 18000L
                    repeatCount = android.animation.ValueAnimator.INFINITE
                    addUpdateListener { phase = it.animatedValue as Float; invalidate() }
                    start()
                }
            }
        }
        override fun onDetachedFromWindow() {
            animator?.cancel(); animator = null
            super.onDetachedFromWindow()
        }
        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            val tint = if (isDark) android.graphics.Color.rgb(150, 165, 255) else android.graphics.Color.rgb(65, 82, 155)
            particles.forEach { p ->
                val y = ((p.y - phase * p.speed * 18f + 1f) % 1f) * height
                paint.color = tint
                paint.alpha = p.alpha
                canvas.drawCircle(p.x * width, y, p.radius * resources.displayMetrics.density, paint)
            }
        }
    }

    private fun buildNativeHome(): View {
        val foreground = if (isDark) Color.WHITE else Color.BLACK
        val secondary = if (isDark) Color.parseColor("#B8B8B8") else Color.parseColor("#666666")
        val page = if (isDark) Color.BLACK else Color.parseColor("#F7F7F7")
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(page)
            clipToPadding = false
            setOnScrollChangeListener { _, _, y, _, oldY ->
                if (y > oldY + dp(8)) setChromeVisible(false)
                else if (y < oldY - dp(8)) setChromeVisible(true)
            }
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(30))
        }
        fun label(value: String, size: Float, color: Int = foreground, bold: Boolean = false) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
                includeFontPadding = false
            }
        fun glass(radius: Float = 24f): android.graphics.drawable.Drawable =
            rounded(if (isDark) Color.rgb(17,17,17) else Color.WHITE, radius).apply {
                setStroke(dp(1), if (isDark) Color.rgb(54,54,54) else Color.rgb(220,220,220))
            }

        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val greeting = when (hour) {
            in 5..11 -> "GOOD MORNING"
            in 12..16 -> "GOOD AFTERNOON"
            in 17..21 -> "GOOD EVENING"
            else -> "WELCOME BACK"
        }
        body.addView(label(greeting, 12f, secondary, true).apply {
            letterSpacing = .22f
            setPadding(0, dp(42), 0, dp(16))
        })
        body.addView(label("Where to?", 48f, foreground, true).apply {
            letterSpacing = -.055f
            setPadding(0, 0, 0, dp(12))
        })
        val underline = View(this).apply {
            background = rounded(foreground, 999f)
        }
        body.addView(underline, LinearLayout.LayoutParams(dp(112), dp(4)).apply {
            bottomMargin = dp(22)
        })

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
        search.removeAllViews()
        search.addView(label("Search or enter URL", 14f, secondary), LinearLayout.LayoutParams(0, dp(48), 1f))
        search.addView(label("↗", 20f, foreground))
        body.addView(search, LinearLayout.LayoutParams(-1, dp(50)).apply {
            bottomMargin = dp(24)
        })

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
            Dock("Add", "", R.drawable.ic_add)
        )
        links.addAll(readPinnedShortcuts().map { Dock(it.first,it.second,shortcutIcon(it.first,it.second)) })
        val dockOrder = (prefs.getString("home_dock_order", "") ?: "").split("|").filter { it.isNotBlank() }
        val orderedLinks = links.sortedBy { item ->
            val at = dockOrder.indexOf(item.name)
            if (at < 0) Int.MAX_VALUE else at
        }
        val dock = android.widget.GridLayout(this).apply {
            columnCount = 3
            useDefaultMargins = false
            alignmentMode = android.widget.GridLayout.ALIGN_BOUNDS
        }
        orderedLinks.forEachIndexed { index, item ->
            val tile = LinearLayout(this).apply {
                tag = item.name
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(dp(3), dp(4), dp(3), dp(4))
                background = rippleSurface(Color.TRANSPARENT, 999f)
                contentDescription = item.name
                setOnClickListener {
                    if (item.name == "Add") createShortcutDialog()
                    else {
                        tabHome[current] = false
                        navigate(item.url)
                    }
                }
                setOnLongClickListener { dragged ->
                    if (item.name == "Add") {
                        createShortcutDialog()
                    } else if (item.name in listOf("YouTube","Claude","GitHub","Gmail","Google","ChatGPT","Drive")) {
                        Toast.makeText(this@MainActivity, "Built-in shortcuts cannot be removed. Long-press a pinned website to edit or remove it.", Toast.LENGTH_LONG).show()
                    } else {
                        managePinnedShortcut(item.name, item.url)
                    }
                    true
                }
                setOnDragListener { target, event ->
                    if (event.action == android.view.DragEvent.ACTION_DROP) {
                        val source = event.localState as? String
                        val targetName = target.tag as? String
                        if (source != null && targetName != null && source != targetName) {
                            val names = orderedLinks.map { it.name }.toMutableList()
                            val from = names.indexOf(source)
                            val to = names.indexOf(targetName)
                            if (from >= 0 && to >= 0) {
                                val moved = names.removeAt(from)
                                names.add(to, moved)
                                prefs.edit().putString("home_dock_order", names.joinToString("|")).apply()
                                showActive()
                            }
                        }
                    }
                    true
                }
            }
            val circle = FrameLayout(this).apply {
                background = rounded(if(isDark) Color.rgb(24,24,24) else Color.WHITE,999f)
                elevation = dp(7).toFloat()
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(item.icon)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    imageTintList = if (item.name == "Add") android.content.res.ColorStateList.valueOf(foreground) else null
                    contentDescription = item.name
                }, FrameLayout.LayoutParams(dp(27), dp(27), Gravity.CENTER))
            }
            tile.addView(circle, LinearLayout.LayoutParams(dp(54), dp(54)))
            tile.addView(label(item.name, 12f, foreground, true).apply {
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

        val recent = tabs.indices.filter { it != current && tabHome.getOrNull(it) != true }.takeLast(3).reversed()
        if (recent.isNotEmpty()) {
            body.addView(label("RECENTLY OPENED", 10f, secondary, true).apply {
                letterSpacing = .16f
                setPadding(0, dp(18), 0, dp(10))
            })
            recent.forEach { index ->
                body.addView(label(tabs[index].title ?: tabs[index].url ?: "Website", 13f, foreground).apply {
                    background = glass(18f)
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                    isClickable = true
                    setOnClickListener { current = index; showActive() }
                }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            }
        }
        scroll.setBackgroundColor(Color.TRANSPARENT)
        scroll.addView(body)
        val homeRoot = FrameLayout(this).apply {
            setBackgroundColor(page)
            addView(HomeParticleView(this@MainActivity), FrameLayout.LayoutParams(-1, -1))
            addView(scroll, FrameLayout.LayoutParams(-1, -1))
        }
        return homeRoot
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
        // Updating a title for the same URL replaces its old entry; URL changes are
        // handled by removing the previous URL in the edit flow below.
        saved.removeAll { it.substringAfter("|", "") == cleanUrl || it.substringBefore("|").equals(cleanTitle, true) }
        saved.add("$cleanTitle|$cleanUrl")
        if (!prefs.edit().putStringSet("quick_access", saved).commit()) return false
        if (tabs.isNotEmpty() && tabHome.getOrNull(current) == true) showActive()
        Toast.makeText(this, "Pinned $cleanTitle to Home", Toast.LENGTH_SHORT).show()
        return true
    }

    private fun managePinnedShortcut(name: String, url: String) {
        AlertDialog.Builder(this).setTitle(name)
            .setItems(arrayOf("Edit shortcut", "Remove from Home")) { _, choice ->
                when(choice) {
                    0 -> createShortcutDialog(name, url)
                    1 -> {
                        val saved=(prefs.getStringSet("quick_access", emptySet()) ?: emptySet()).toMutableSet()
                        saved.removeAll { it.substringAfter("|", "") == url }
                        prefs.edit().putStringSet("quick_access", saved).apply()
                        prefs.edit().remove("home_dock_order").apply()
                        if (tabs.isNotEmpty() && tabHome.getOrNull(current) == true) showActive()
                        Toast.makeText(this, "Removed $name from Home", Toast.LENGTH_SHORT).show()
                    }
                }
            }.show()
    }

    private fun createShortcutDialog(existingName: String = "", existingUrl: String = "") {
        val editing = existingUrl.isNotBlank()
        val name = EditText(this).apply {
            hint = "Shortcut name"; setTextColor(fg); setHintTextColor(muted); setSingleLine(true)
            setText(existingName)
        }
        val url = EditText(this).apply {
            hint = "Website address"; setTextColor(fg); setHintTextColor(muted); setSingleLine(true)
            setText(existingUrl.ifBlank { active()?.url?.takeIf { it.startsWith("http") } ?: "" })
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), dp(4))
            addView(name, LinearLayout.LayoutParams(-1, dp(54)))
            addView(url, LinearLayout.LayoutParams(-1, dp(54)))
        }
        val dialog = AlertDialog.Builder(this).setTitle(if (editing) "Edit Home shortcut" else "Pin website to Home")
            .setMessage("Enter a shortcut name and website address. example.com is accepted.")
            .setView(fields).setPositiveButton("Pin", null).setNegativeButton("Cancel", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val newUrl = url.text.toString().trim().let { if (it.isNotBlank() && !it.contains("://")) "https://$it" else it }
                if (editing) {
                    val saved=(prefs.getStringSet("quick_access", emptySet()) ?: emptySet()).toMutableSet()
                    saved.removeAll { it.substringAfter("|", "") == existingUrl }
                    prefs.edit().putStringSet("quick_access", saved).apply()
                }
                if (savePinnedShortcut(name.text.toString(), newUrl)) dialog.dismiss()
                else Toast.makeText(this, "Enter a name and valid website address", Toast.LENGTH_LONG).show()
            }
        }
        dialog.show()
    }

    private fun homeHtml(): String {
        val bg=if(isDark) "#0b0e16" else "#f4f6fb"
        val card=if(isDark) "#171d2b" else "#ffffff"
        val fg=if(isDark) "#f4f6fc" else "#172033"
        val mutedHtml=if(isDark) "#9ba8bd" else "#68758b"
        val ac=String.format("#%06X",0xFFFFFF and accent)
        return """
        <html><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
        *{box-sizing:border-box}body{margin:0;padding:25px 18px;background:$bg;color:$fg;font-family:Arial}
        .eyebrow{font-size:11px;color:$mutedHtml;letter-spacing:2px;font-weight:bold;margin-top:10px}
        h1{font-size:32px;line-height:1.1;margin:10px 0 8px;letter-spacing:-1px}.sub{font-size:13px;color:$mutedHtml;margin-bottom:24px}
        form{display:flex;align-items:center;gap:8px;padding:7px;background:$card;border:1px solid ${ac}66;border-radius:17px;min-height:64px;width:100%}input{flex:1;width:0;min-width:0;background:transparent;color:$fg;border:0;outline:0;padding:12px 10px;font-size:16px}button{border:0;background:$ac;color:#FFFFFF;border-radius:13px;padding:0 18px;font-weight:bold;min-height:50px;min-width:92px;font-size:14px;touch-action:manipulation}
        .heading{display:flex;justify-content:space-between;margin:27px 2px 13px;font-size:14px;font-weight:bold}.heading small{color:$mutedHtml;font-size:10px}
        .grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:13px}.tile{background:$card;border:1px solid ${ac}22;border-radius:18px;text-decoration:none;color:$fg;text-align:center;padding:18px 10px;min-height:112px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:9px;touch-action:manipulation}.ico{display:flex;align-items:center;justify-content:center;width:48px;height:48px;border-radius:15px;background:${card};}.ico svg{width:30px;height:30px;display:block}.name{font-size:14px;font-weight:bold}.tile:active{transform:scale(.98);border-color:$ac}@media(min-width:600px){.grid{grid-template-columns:repeat(3,minmax(0,1fr))}}
        .workspace{margin-top:23px;padding:16px;border-radius:17px;background:linear-gradient(130deg,${ac}30,${ac}08);border:1px solid ${ac}55}
        .workspace b{font-size:14px}.workspace p{font-size:12px;color:$mutedHtml;margin:7px 0 0}
        .foot{text-align:center;color:$mutedHtml;font-size:10px;letter-spacing:1px;margin-top:27px}
        </style></head><body><div class="eyebrow">WELCOME TO</div><h1>Browse beyond.<br><span style="color:$ac">EZ Browser.</span></h1>
        <div class="sub">Your space for work, discovery and everything online.</div>
        <form action="ezflexz://search" method="get"><input name="q" type="search" placeholder="Search anything or enter a URL" autocomplete="off"><button type="submit">Search</button></form>
        <div class="heading">Quick access <small>YOUR EVERYDAY WEB</small></div><div class="grid">
        <a class="tile" href="https://www.google.com"><span class="ico"><svg viewBox="0 0 24 24" aria-label="Google"><path fill="#4285F4" d="M12.48 10.92v3.28h7.84c-.24 1.84-.853 3.187-1.787 4.133-1.147 1.147-2.933 2.4-6.053 2.4-4.827 0-8.6-3.893-8.6-8.72s3.773-8.72 8.6-8.72c2.6 0 4.507 1.027 5.907 2.347l2.307-2.307C18.747 1.44 16.133 0 12.48 0 5.867 0 .307 5.387.307 12s5.56 12 12.173 12c3.573 0 6.267-1.173 8.373-3.36 2.16-2.16 2.84-5.213 2.84-7.667 0-.76-.053-1.467-.173-2.053H12.48z"/></svg></span><span class="name">Google</span></a>
        <a class="tile" href="https://www.youtube.com"><span class="ico"><svg viewBox="0 0 24 24" aria-label="YouTube"><path fill="#FF0033" d="M23.498 6.186a3.016 3.016 0 0 0-2.122-2.136C19.505 3.545 12 3.545 12 3.545s-7.505 0-9.377.505A3.017 3.017 0 0 0 .502 6.186C0 8.07 0 12 0 12s0 3.93.502 5.814a3.016 3.016 0 0 0 2.122 2.136c1.871.505 9.376.505 9.376.505s7.505 0 9.377-.505a3.015 3.015 0 0 0 2.122-2.136C24 15.93 24 12 24 12s0-3.93-.502-5.814zM9.545 15.568V8.432L15.818 12l-6.273 3.568z"/></svg></span><span class="name">YouTube</span></a>
        <a class="tile" href="https://chatgpt.com"><span class="ico"><svg viewBox="0 0 716 716" aria-label="ChatGPT"><path fill="#FFFFFF" d="M508.749 317.399c8.028-30.085.242-63.515-23.36-87.117-23.601-23.601-57.029-31.387-87.116-23.359-22.042-21.995-54.883-31.967-87.125-23.327-32.242 8.638-55.698 33.696-63.788 63.765-30.069 8.09-55.127 31.549-63.765 63.788-8.638 32.242 1.332 65.083 23.329 87.125-8.028 30.085-.241 63.515 23.36 87.117 23.601 23.601 57.029 31.388 87.117 23.359 22.041 21.995 54.885 31.967 87.124 23.329 32.242-8.638 55.698-33.695 63.788-63.764 30.07-8.091 55.127-31.549 63.765-63.789s-1.331-65.083-23.329-87.124zm-37.85-72.623c15.993 15.994 22.589 37.825 19.788 58.636l-75.11-43.366a10.23 10.23 0 0 0-10.232 0l-87.944 50.774v-33.294a6.59 6.59 0 0 1 3.275-5.689l66.968-38.663c26.534-14.821 60.702-10.951 83.257 11.602zm-113.062 66.368 40.438 23.347v46.694l-40.438 23.347-40.439-23.347v-46.694zm-93.061-41.451c.431-30.388 20.868-58.044 51.677-66.3 21.847-5.853 44.052-.649 60.674 12.18l-75.113 43.364a10.23 10.23 0 0 0-5.116 8.861v101.548l-28.833-16.647a6.59 6.59 0 0 1-3.289-5.682v-77.326zm-61.385 46.761c5.853-21.846 21.463-38.476 40.885-46.455v86.731c0 3.654 1.95 7.033 5.116 8.861l87.945 50.774-28.834 16.648a6.59 6.59 0 0 1-6.564.007l-66.968-38.663c-26.103-15.568-39.833-47.096-31.58-77.903M244.775 470.9c-15.994-15.994-22.589-37.825-19.789-58.636l75.11 43.366a10.24 10.24 0 0 0 10.232 0l87.945-50.774v33.293a6.59 6.59 0 0 1-3.276 5.69l-66.968 38.663c-26.534 14.82-60.702 10.95-83.257-11.602zm206.122-24.918c-.431 30.389-20.868 58.045-51.677 66.301-21.847 5.853-44.052.649-60.673-12.181l75.112-43.364a10.23 10.23 0 0 0 5.116-8.861V346.329l28.834 16.648a6.59 6.59 0 0 1 3.288 5.682v77.326zm61.385-46.761c-5.853 21.847-21.463 38.476-40.885 46.455v-86.73a10.23 10.23 0 0 0-5.116-8.861l-87.945-50.774 28.834-16.648a6.59 6.59 0 0 1 6.564-.008l66.968 38.663c26.103 15.569 39.834 47.097 31.58 77.903"/></svg></span><span class="name">ChatGPT</span></a>
        <a class="tile" href="https://claude.ai"><span class="ico"><svg viewBox="0 0 24 24" aria-label="Claude"><path fill="#D97757" d="m4.7144 15.9555 4.7174-2.6471.079-.2307-.079-.1275h-.2307l-.7893-.0486-2.6956-.0729-2.3375-.0971-2.2646-.1214-.5707-.1215-.5343-.7042.0546-.3522.4797-.3218.686.0608 1.5179.1032 2.2767.1578 1.6514.0972 2.4468.255h.3886l.0546-.1579-.1336-.0971-.1032-.0972L6.973 9.8356l-2.55-1.6879-1.3356-.9714-.7225-.4918-.3643-.4614-.1578-1.0078.6557-.7225.8803.0607.2246.0607.8925.686 1.9064 1.4754 2.4893 1.8336.3643.3035.1457-.1032.0182-.0728-.164-.2733-1.3539-2.4467-1.445-2.4893-.6435-1.032-.17-.6194c-.0607-.255-.1032-.4674-.1032-.7285L6.287.1335 6.6997 0l.9957.1336.419.3642.6192 1.4147 1.0018 2.2282 1.5543 3.0296.4553.8985.2429.8318.091.255h.1579v-.1457l.1275-1.706.2368-2.0947.2307-2.6957.0789-.7589.3764-.9107.7468-.4918.5828.2793.4797.686-.0668.4433-.2853 1.8517-.5586 2.9021-.3643 1.9429h.2125l.2429-.2429.9835-1.3053 1.6514-2.0643.7286-.8196.85-.9046.5464-.4311h1.0321l.759 1.1293-.34 1.1657-1.0625 1.3478-.8804 1.1414-1.2628 1.7-.7893 1.36.0729.1093.1882-.0183 2.8535-.607 1.5421-.2794 1.8396-.3157.8318.3886.091.3946-.3278.8075-1.967.4857-2.3072.4614-3.4364.8136-.0425.0304.0486.0607 1.5482.1457.6618.0364h1.621l3.0175.2247.7892.522.4736.6376-.079.4857-1.2142.6193-1.6393-.3886-3.825-.9107-1.3113-.3279h-.1822v.1093l1.0929 1.0686 2.0035 1.8092 2.5075 2.3314.1275.5768-.3218.4554-.34-.0486-2.2039-1.6575-.85-.7468-1.9246-1.621h-.1275v.17l.4432.6496 2.3436 3.5214.1214 1.0807-.17.3521-.6071.2125-.6679-.1214-1.3721-1.9246L14.38 17.959l-1.1414-1.9428-.1397.079-.674 7.2552-.3156.3703-.7286.2793-.6071-.4614-.3218-.7468.3218-1.4753.3886-1.9246.3157-1.53.2853-1.9004.17-.6314-.0121-.0425-.1397.0182-1.4328 1.9672-2.1796 2.9446-1.7243 1.8456-.4128.164-.7164-.3704.0667-.6618.4008-.5889 2.386-3.0357 1.4389-1.882.929-1.0868-.0062-.1579h-.0546l-6.3385 4.1164-1.1293.1457-.4857-.4554.0608-.7467.2307-.2429 1.9064-1.3114Z"/></svg></span><span class="name">Claude</span></a>
        <a class="tile" href="https://app.netlify.com/"><span class="ico"><svg viewBox="0 0 24 24" aria-label="Netlify"><path fill="#32A6A8" d="m9.793 12.405 10.299 3.13c.347.106.561.053.775-.161l2.943-2.916a.616.616 0 0 0 0-.91l-2.943-2.915c-.214-.214-.428-.268-.776-.161l-10.298 3.13c-.428.133-.428.668 0 .802m-1.846 1.391L7.92 19.36c0 .562.107.855.374 1.123l3.29 3.316c.268.268.589.268.83 0l2.835-2.835c.268-.267.268-.562 0-.83l-6.607-6.606c-.294-.295-.695-.134-.695.267m0-3.585c-.027.402.401.562.696.268l6.607-6.607c.267-.268.267-.589 0-.83L12.415.18c-.24-.24-.562-.24-.83 0l-3.29 3.317c-.267.267-.374.481-.374.83zm-4.092 5.03c-.268.268-.562.268-.83 0L.19 12.405c-.267-.24-.267-.562 0-.83L3.025 8.74c.268-.267.562-.267.83 0l2.835 2.835c.267.268.267.589 0 .83z"/></svg></span><span class="name">Netlify dashboard</span></a>
        <a class="tile" href="https://vercel.com/dashboard"><span class="ico"><svg viewBox="0 0 24 24" aria-label="Vercel"><path fill="#FFFFFF" d="m12 1.608 12 20.784H0z"/></svg></span><span class="name">Vercel</span></a></div>
        <div class="workspace"><b>▣  $activeWorkspace workspace</b><p>Tap the workspace chip above to switch between separate account sessions.</p></div>
        <div class="foot">YOUR WEB. YOUR WAY.</div></body></html>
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

    private fun showTabs() {
        if (tabs.isEmpty()) return
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(background()) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(16), dp(16), dp(12)) }
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleBox.addView(TextView(this).apply { text = "Your tabs"; textSize = 23f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
        titleBox.addView(TextView(this).apply { text = "${tabs.size} open pages · Tap a card to switch"; textSize = 11f; setTextColor(muted) })
        header.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply { text = "＋"; textSize = 25f; gravity = Gravity.CENTER; setTextColor(accent); background = rippleSurface(surfaceSubtle(), 999f); setOnClickListener { dialog.dismiss(); addTab("ezflexz://home") } }, LinearLayout.LayoutParams(dp(44), dp(44)))
        page.addView(header)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(16), dp(4), dp(16), dp(12)) }
        fun chip(label: String, run: () -> Unit) { actions.addView(TextView(this).apply { text = label; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg); gravity = Gravity.CENTER; setPadding(dp(14), dp(10), dp(14), dp(10)); background = rippleSurface(surfaceSubtle(), 999f); setOnClickListener { run() } }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) }) }
        chip("New tab") { dialog.dismiss(); addTab("ezflexz://home") }
        chip("Restore closed") { if (recentlyClosedTabs.isEmpty()) Toast.makeText(this, "No recently closed tabs", Toast.LENGTH_SHORT).show() else { val url = recentlyClosedTabs.removeAt(recentlyClosedTabs.lastIndex); dialog.dismiss(); addTab(url) } }
        page.addView(actions)
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(4), dp(16), dp(24)) }
        tabs.indices.reversed().forEach { index ->
            val web = tabs[index]
            val scope = "tab:" + tabGuardIds[index]
            val locked = branchGuard.isProtected(scope)
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(15), dp(14), dp(15), dp(12)); background = rippleSurface(if (index == current) surfaceActive() else surfaceCard(), 22f); isClickable = true; isFocusable = true }
            val topLine = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            topLine.addView(TextView(this).apply { text = if (tabPrivate[index]) "PRIVATE · LIMITED" else "TAB ${index + 1}"; textSize = 9f; letterSpacing = 1f; typeface = Typeface.DEFAULT_BOLD; setTextColor(if (tabPrivate[index]) muted else fg) }, LinearLayout.LayoutParams(0, -2, 1f))
            topLine.addView(TextView(this).apply { text = if (index == current) "● ACTIVE" else "○ OPEN"; textSize = 9f; typeface = Typeface.DEFAULT_BOLD; setTextColor(if (index == current) fg else muted) })
            card.addView(topLine)
            card.addView(TextView(this).apply { text = web.title?.takeIf { it.isNotBlank() } ?: web.url ?: "New tab"; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg); maxLines = 2; setPadding(0, dp(9), 0, dp(4)) })
            card.addView(TextView(this).apply { text = web.url ?: "Start page"; textSize = 10f; setTextColor(muted); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12), 0, 0) }
            fun action(label: String, run: () -> Unit) { buttons.addView(TextView(this).apply { text = label; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg); gravity = Gravity.CENTER; setPadding(dp(11), dp(9), dp(11), dp(9)); background = rippleSurface(surfaceChip(), 999f); setOnClickListener { run() } }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(7) }) }
            action("Open") { dialog.dismiss(); switchToTab(index) }
            action(if (locked) "Protection settings" else "Protect") { dialog.dismiss(); configureTabProtection(index) }
            action("⋯") {
                val options = if (locked) arrayOf("Open tab", "Protection settings", "Close tab") else arrayOf("Open tab", "Protect tab", "Close tab")
                AlertDialog.Builder(this).setTitle("Tab options").setItems(options) { _, selected ->
                    if (locked) when (selected) { 0 -> switchToTab(index); 1 -> configureTabProtection(index); 2 -> closeTabAt(index) }
                    else when (selected) { 0 -> switchToTab(index); 1 -> configureTabProtection(index); 2 -> closeTabAt(index) }
                }.show()
            }
            card.addView(buttons)
            card.setOnClickListener { dialog.dismiss(); switchToTab(index) }
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(11) })
        }
        scroll.addView(list); page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(page); dialog.show()
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent); setLayout(-1, -1); setGravity(Gravity.CENTER) }
    }

    private fun switchToTab(index: Int) {
        if (index !in tabs.indices) return
        val branchName = tabWorkspaces.getOrNull(index) ?: "Personal"
        val branchScope = "branch:" + branchName
        val tabScope = "tab:" + tabGuardIds[index]
        fun unlockTabIfNeeded() {
            if (!branchGuard.isProtected(tabScope)) {
                current = index
                activeWorkspace = branchName
                prefs.edit().putString("workspace_active", branchName).apply()
                showActive()
            } else {
                unlockProtectedScope(tabScope, "Unlock protected tab") {
                    current = index
                    activeWorkspace = branchName
                    prefs.edit().putString("workspace_active", branchName).apply()
                    showActive()
                }
            }
        }
        // Branch authentication is required before a tab-level PIN is considered.
        if (branchGuard.isProtected(branchScope)) {
            unlockProtectedScope(branchScope, "Unlock branch · " + branchName) { unlockTabIfNeeded() }
        } else unlockTabIfNeeded()
    }

    // Every protected tab/branch is authenticated only by its own EZ Browser PIN.
    // Android device credentials and system biometrics are deliberately never invoked here.
    private fun showEzPinKeypad(title:String, subtitle:String, digits:Int, actionLabel:String,
                                onRecovery:(()->Unit)?=null, onSubmit:(String)->Unit) {
        val dialog=android.app.Dialog(this)
        val page=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; setPadding(dp(22),dp(22),dp(22),dp(18))
            background=rounded(surfaceHeader(),28f)
        }
        page.addView(TextView(this).apply { text=title; textSize=22f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg) })
        page.addView(TextView(this).apply { text=subtitle; textSize=11f; setTextColor(muted); setPadding(0,dp(6),0,dp(16)) })
        val entered=StringBuilder()
        // Render one fixed-width cell per selected PIN digit. No text-spacing tricks:
        // four-digit PINs always show four cells and six-digit PINs always show six.
        val display=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER
            background=rounded(surfaceRaised(),16f); setPadding(dp(8),dp(10),dp(8),dp(10))
        }
        val cells=(0 until digits).map {
            TextView(this).apply {
                text="○"; textSize=22f; gravity=Gravity.CENTER; setTextColor(fg)
                background=rounded(surfaceHeader(),10f)
            }.also { cell ->
                display.addView(cell,LinearLayout.LayoutParams(0,dp(38),1f).apply {
                    marginStart=dp(3); marginEnd=dp(3)
                })
            }
        }
        fun refresh(){ cells.forEachIndexed { index, cell ->
            cell.text=if(index<entered.length) "●" else "○"
            cell.setTextColor(if(index<entered.length) accent else muted)
        } }
        refresh()
        page.addView(display,LinearLayout.LayoutParams(-1,dp(60)).apply { bottomMargin=dp(12) })
        val grid=android.widget.GridLayout(this).apply { columnCount=3; useDefaultMargins=false }
        fun addKey(label:String,run:()->Unit){
            val key=TextView(this).apply {
                text=label; textSize=if(label.length>1) 13f else 22f; gravity=Gravity.CENTER
                setTextColor(fg); background=rippleSurface(surfaceRaised(),15f)
                isClickable=true; isFocusable=true; setOnClickListener { run() }
            }
            grid.addView(key,android.widget.GridLayout.LayoutParams(
                android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED,1f),
                android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED,1f)
            ).apply { width=0; height=dp(52); setMargins(dp(4),dp(4),dp(4),dp(4)) })
        }
        for(n in 1..9) addKey(n.toString()){if(entered.length<digits){entered.append(n);refresh()}}
        addKey("Clear"){entered.clear();refresh()}
        addKey("0"){if(entered.length<digits){entered.append('0');refresh()}}
        addKey("⌫"){if(entered.isNotEmpty()){entered.deleteCharAt(entered.lastIndex);refresh()}}
        page.addView(grid)
        val buttons=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL; setPadding(0,dp(10),0,0) }
        buttons.addView(TextView(this).apply {
            text="Cancel"; textSize=12f; gravity=Gravity.CENTER; setTextColor(muted)
            setPadding(dp(16),dp(12),dp(16),dp(12)); setOnClickListener { dialog.dismiss() }
        },LinearLayout.LayoutParams(0,-2,1f))
        buttons.addView(TextView(this).apply {
            text=actionLabel; textSize=12f; typeface=Typeface.DEFAULT_BOLD; gravity=Gravity.CENTER
            setTextColor(if(isDark) Color.BLACK else Color.WHITE)
            background=rounded(if(isDark) Color.WHITE else Color.BLACK,999f)
            setPadding(dp(22),dp(12),dp(22),dp(12))
            setOnClickListener {
                if(entered.length!=digits) Toast.makeText(this@MainActivity,"Enter all $digits digits",Toast.LENGTH_SHORT).show()
                else { val value=entered.toString(); entered.clear(); dialog.dismiss(); onSubmit(value) }
            }
        })
        page.addView(buttons)
        if(onRecovery!=null) page.addView(TextView(this).apply {
            text="USE RECOVERY CODE"; textSize=10f; gravity=Gravity.CENTER; setTextColor(muted)
            setPadding(0,dp(12),0,0); setOnClickListener { dialog.dismiss(); onRecovery() }
        })
        dialog.setContentView(page); dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((resources.displayMetrics.widthPixels*.88f).toInt(),-2)
            setGravity(Gravity.CENTER); setDimAmount(.62f)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
    }

    private fun <T> runSecurityTask(work:()->T,done:(Result<T>)->Unit){
        // Argon2id is intentionally memory-hard. Run it off the UI thread and show a
        // lightweight progress surface so the browser remains responsive while it works.
        val content=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(22),dp(20),dp(22),dp(20)); background=rounded(surfaceHeader(),20f)
        }
        content.addView(ProgressBar(this),LinearLayout.LayoutParams(dp(28),dp(28)))
        content.addView(TextView(this).apply {
            text="Verifying securely…"; textSize=13f; setTextColor(fg)
            setPadding(dp(14),0,0,0)
        })
        val progress=android.app.Dialog(this)
        progress.setContentView(content)
        progress.setCancelable(false)
        progress.show()
        progress.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((resources.displayMetrics.widthPixels*.78f).toInt(),-2)
            setGravity(Gravity.CENTER)
        }
        securityExecutor.execute {
            val result=runCatching(work)
            securityHandler.post {
                if(!isFinishing && !isDestroyed) {
                    progress.dismiss()
                    done(result)
                } else runCatching { progress.dismiss() }
            }
        }
    }

    private fun showRecoveryCodeDialog(onRecovered:(String)->Unit){
        val code=EditText(this).apply {
            hint="Paste one-time recovery code"
            inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            setTextColor(fg); setPadding(dp(16),dp(12),dp(16),dp(12)); background=rounded(surfaceRaised(),14f)
        }
        AlertDialog.Builder(this).setTitle("Recovery code")
            .setMessage("Paste the one-time recovery code for this protected item.")
            .setView(code).setPositiveButton("Continue"){_,_->onRecovered(code.text.toString().trim())}
            .setNegativeButton("Cancel",null).show()
    }

    private fun unlockProtectedScope(scope: String, title: String, onUnlocked: () -> Unit) {
        val policy = branchGuard.policy(scope)
        if (policy == null || !policy.enabled) { onUnlocked(); return }
        fun askRecovery(){
            showRecoveryCodeDialog { code ->
                runSecurityTask({branchGuard.verifyRecovery(scope,code)}) { result ->
                    when(result.getOrNull()){
                        is BranchGuardStore.VerifyResult.Success -> configureProtection(scope,"Create a new PIN","Protection reset"){onUnlocked()}
                        is BranchGuardStore.VerifyResult.LockedOut -> Toast.makeText(this,"Too many attempts. Try again later.",Toast.LENGTH_LONG).show()
                        else -> Toast.makeText(this,"Invalid recovery code",Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        val pinUnlock = {
            showEzPinKeypad(title,"Enter this item's unique ${policy.pinDigits}-digit EZ Browser PIN.",policy.pinDigits,"Unlock",{askRecovery()}) { value ->
                runSecurityTask({branchGuard.verifyPin(scope,value)}) { result ->
                    when(result.getOrNull()){
                        is BranchGuardStore.VerifyResult.Success -> onUnlocked()
                        is BranchGuardStore.VerifyResult.LockedOut -> {
                            if (scope == "history") handleFailedHistoryUnlock()
                            Toast.makeText(this,"Too many attempts. Try again later.",Toast.LENGTH_LONG).show()
                        }
                        else -> {
                            if (scope == "history") handleFailedHistoryUnlock()
                            Toast.makeText(this,"Incorrect item PIN",Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
        if (biometricAvailable()) {
            AlertDialog.Builder(this).setTitle(title)
                .setMessage("Unlock with your fingerprint or enter your EZ Browser PIN.")
                .setPositiveButton("Fingerprint") { _, _ -> authenticateBiometric("Unlock EZ Browser") { success ->
                    if (success) { prefs.edit().putBoolean("biometric_scope_" + scope, true).apply(); onUnlocked() } else pinUnlock()
                } }
                .setNegativeButton("Use PIN") { _, _ -> pinUnlock() }
                .show()
        } else pinUnlock()
    }

    private fun biometricAvailable(): Boolean =
        androidx.biometric.BiometricManager.from(this).canAuthenticate(
            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS

    private fun authenticateBiometric(title: String, callback: (Boolean) -> Unit) {
        if (!biometricAvailable()) {
            Toast.makeText(this, "Set up a fingerprint in Android Settings first.", Toast.LENGTH_LONG).show()
            callback(false)
            return
        }
        val prompt = androidx.biometric.BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) {
                    callback(true)
                }
                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    if (code != androidx.biometric.BiometricPrompt.ERROR_USER_CANCELED &&
                        code != androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                        Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                    }
                    callback(false)
                }
                override fun onAuthenticationFailed() {
                    Toast.makeText(this@MainActivity, "Fingerprint not recognised. Try again.", Toast.LENGTH_SHORT).show()
                }
            }
        )
        val info = androidx.biometric.BiometricPrompt.PromptInfo.Builder()
            .setTitle(title).setSubtitle("Verify your identity to continue")
            .setNegativeButtonText("Use PIN")
            .setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        prompt.authenticate(info)
    }

    private fun handleFailedHistoryUnlock() {
        runSecurityTask({ branchGuard.failedAttempts("history") }) { result ->
            val attempts = result.getOrDefault(0)
            if (attempts > 3 && !prefs.getBoolean("history_lock_auto_cleared", false)) {
                prefs.edit().remove("history").putBoolean("history_lock_auto_cleared", true).apply()
                tabs.forEach { it.clearHistory() }
                Toast.makeText(this, "History was automatically cleared after more than 3 incorrect PIN attempts.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun manageHistoryProtection() {
        val scope = "history"
        if (!branchGuard.isProtected(scope)) {
            AlertDialog.Builder(this).setTitle("Lock browsing history?")
                .setMessage("History will require its own EZ Browser PIN whenever someone opens it. After more than 3 incorrect PIN attempts, the saved browsing history will be automatically cleared.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Set history PIN") { _, _ ->
                    configureProtection(scope, "Protect browsing history", "History protected") {
                        prefs.edit().putBoolean("history_lock_auto_cleared", false).apply()
                        showSaved("history", "History", true)
                    }
                }.show()
            return
        }
        val digits = branchGuard.policy(scope)?.pinDigits ?: 4
        showEzPinKeypad("Remove history lock", "Enter the history PIN to disable history protection.", digits, "Remove") { pin ->
            runSecurityTask({ branchGuard.disable(scope, pin) }) { result ->
                if (result.getOrDefault(false)) {
                    prefs.edit().putBoolean("history_lock_auto_cleared", false).apply()
                    Toast.makeText(this, "History lock removed", Toast.LENGTH_SHORT).show()
                    showSaved("history", "History", true)
                } else Toast.makeText(this, "Incorrect history PIN", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun configureTabProtection(index: Int) {
        if (index !in tabs.indices) return
        configureProtection("tab:" + tabGuardIds[index], "Protect tab", "Tab protected") {
            if (index == current) { if (tabs.size > 1) switchToTab(if (index == 0) 1 else 0) else addTab("ezflexz://home") }
            showTabs()
        }
    }

    private fun configureProtection(scope:String,title:String,successMessage:String,afterSave:()->Unit){
        val choices=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(22),dp(8),dp(22),dp(4)) }
        val four=RadioButton(this).apply { text="4-digit unique EZ Browser PIN"; setTextColor(fg); isChecked=true }
        val six=RadioButton(this).apply { text="6-digit unique EZ Browser PIN"; setTextColor(fg) }
        choices.addView(RadioGroup(this).apply { orientation=RadioGroup.VERTICAL; addView(four); addView(six) })
        AlertDialog.Builder(this).setTitle(title)
            .setMessage("Create a private PIN for this tab or branch. It is separate from your phone lock.")
            .setView(choices).setPositiveButton("Continue",null).setNegativeButton("Cancel",null)
            .create().also { intro ->
                intro.setOnShowListener {
                    intro.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val digits=if(six.isChecked) 6 else 4
                        intro.dismiss()
                        showEzPinKeypad("Create EZ Browser PIN","Choose a unique $digits-digit PIN.",digits,"Continue"){ first ->
                            showEzPinKeypad("Confirm EZ Browser PIN","Re-enter the same $digits digits.",digits,"Save"){ second ->
                                if(first!=second){
                                    Toast.makeText(this,"PINs do not match. Try again.",Toast.LENGTH_SHORT).show()
                                    configureProtection(scope,title,successMessage,afterSave)
                                }else runSecurityTask({branchGuard.configure(scope,first,digits,false,false)}){ result ->
                                    result.onSuccess { recoveryCode ->
                                        Toast.makeText(this,successMessage,Toast.LENGTH_SHORT).show()
                                        fun showRecoveryCode() {
                                            AlertDialog.Builder(this).setTitle("Save recovery code")
                                                .setMessage("Keep this one-time recovery code somewhere safe. It will not be shown again.\\n\\n$recoveryCode")
                                                .setPositiveButton("I've saved it"){_,_->afterSave()}
                                                .setCancelable(false).show()
                                        }
                                        if (biometricAvailable()) {
                                            AlertDialog.Builder(this).setTitle("Enable fingerprint unlock?")
                                                .setMessage("Use your enrolled fingerprint for faster access. Your EZ Browser PIN and recovery code will still work.")
                                                .setPositiveButton("Enable") { _, _ ->
                                                    authenticateBiometric("Enable fingerprint unlock") { verified ->
                                                        if (verified) prefs.edit().putBoolean("biometric_scope_" + scope, true).apply()
                                                        showRecoveryCode()
                                                    }
                                                }
                                                .setNegativeButton("Not now") { _, _ -> showRecoveryCode() }
                                                .setOnCancelListener { showRecoveryCode() }
                                                .show()
                                        } else showRecoveryCode()
                                    }.onFailure { error ->
                                        Toast.makeText(this,error.message ?: "Could not save protection",Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        }
                    }
                }
                intro.show()
            }
    }

    private fun removeTabProtection(index: Int) {
        if (index !in tabs.indices) return
        val scope = "tab:" + tabGuardIds[index]
        if (!branchGuard.isProtected(scope)) {
            Toast.makeText(this, "This tab is not protected", Toast.LENGTH_SHORT).show(); return
        }
        val digits=branchGuard.policy(scope)?.pinDigits ?: 4
        showEzPinKeypad("Remove tab protection","Enter this tab's EZ Browser PIN.",digits,"Remove"){ value ->
            runSecurityTask({branchGuard.disable(scope,value)}){ result ->
                if(result.getOrDefault(false)){Toast.makeText(this,"Tab protection removed",Toast.LENGTH_SHORT).show();showTabs()}
                else Toast.makeText(this,"Incorrect PIN",Toast.LENGTH_SHORT).show()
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
        tabs.removeAt(index); tabPrivate.removeAt(index); tabHome.removeAt(index); tabGuardIds.removeAt(index); tabWorkspaces.removeAt(index)
        if (tabs.isEmpty()) addTab("ezflexz://home") else {
            current = when { current > index -> current - 1; current == index -> (index - 1).coerceAtLeast(0); else -> current }
            showActive(); updateTabCount()
        }
    }

    private fun closeCurrentTab() { closeTabAt(current) }


    private fun downloadsDialog() {
        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        data class DownloadItem(val id:Long,val name:String,val status:Int,val total:Long,val done:Long)
        val items=mutableListOf<DownloadItem>()
        manager.query(DownloadManager.Query())?.use { cur ->
            val idCol=cur.getColumnIndex(DownloadManager.COLUMN_ID)
            val titleCol=cur.getColumnIndex(DownloadManager.COLUMN_TITLE)
            val statusCol=cur.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val totalCol=cur.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val doneCol=cur.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            while(cur.moveToNext()) items.add(DownloadItem(
                cur.getLong(idCol),
                if(titleCol>=0) cur.getString(titleCol)?:"Download" else "Download",
                if(statusCol>=0) cur.getInt(statusCol) else -1,
                if(totalCol>=0) cur.getLong(totalCol) else -1L,
                if(doneCol>=0) cur.getLong(doneCol) else 0L
            ))
        }
        val dialog=android.app.Dialog(this)
        val page=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(background()) }
        val header=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(20),dp(16),dp(16),dp(12)) }
        val heading=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        heading.addView(TextView(this).apply { text="Downloads"; textSize=23f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg) })
        heading.addView(TextView(this).apply { text="${items.size} files · Managed by Android Download Manager"; textSize=10f; setTextColor(muted) })
        header.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
        header.addView(TextView(this).apply { text="↻"; textSize=22f; gravity=Gravity.CENTER; setTextColor(fg); background=rippleSurface(surfaceRaised(),999f); setOnClickListener { dialog.dismiss(); downloadsDialog() } },LinearLayout.LayoutParams(dp(44),dp(44)))
        page.addView(header)
        val search=EditText(this).apply {
            hint="Search downloaded files"; setHintTextColor(muted); setTextColor(fg); textSize=13f
            isSingleLine = true; background=rounded(surfaceRaised(),999f)
            setPadding(dp(16),dp(11),dp(16),dp(11))
        }
        page.addView(search,LinearLayout.LayoutParams(-1,dp(48)).apply { leftMargin=dp(16); rightMargin=dp(16); bottomMargin=dp(10) })
        val filters=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; setPadding(dp(16),dp(2),dp(16),dp(10)) }
        val list=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(16),dp(4),dp(16),dp(24)) }
        val scroll=ScrollView(this).apply { addView(list) }
        var selected="All"
        fun state(item:DownloadItem)=when(item.status){
            DownloadManager.STATUS_SUCCESSFUL->"Completed"
            DownloadManager.STATUS_FAILED->"Failed"
            DownloadManager.STATUS_PAUSED->"Paused"
            DownloadManager.STATUS_PENDING->"Waiting"
            DownloadManager.STATUS_RUNNING->"Downloading"
            else->"Unknown"
        }
        fun render() {
            list.removeAllViews()
            val query=search.text.toString().trim()
            val filtered=items.filter { item ->
                (selected=="All" || (selected=="Video" && item.name.substringAfterLast('.', "").lowercase() in listOf("mp4","mkv","webm","mov")) || (selected=="APK" && item.name.endsWith(".apk",true)) || (selected=="Documents" && item.name.substringAfterLast('.', "").lowercase() in listOf("pdf","doc","docx","txt","xls","xlsx"))) &&
                (query.isBlank() || item.name.contains(query,true))
            }
            if(filtered.isEmpty()) {
                list.addView(TextView(this).apply {
                    text=if(items.isEmpty()) "Nothing downloaded yet\nFiles downloaded through EZ Browser will appear here." else "No matching downloads"
                    textSize=13f; gravity=Gravity.CENTER; setTextColor(muted)
                    background=rounded(surfaceCard(),24f); setPadding(dp(22),dp(48),dp(22),dp(48))
                },LinearLayout.LayoutParams(-1,-2))
            }
            filtered.forEach { item ->
                val percent=if(item.total>0)((item.done*100)/item.total).coerceIn(0,100).toInt() else 0
                val card=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(14),dp(13),dp(14),dp(12)); background=rounded(surfaceCard(),20f) }
                val line=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
                line.addView(TextView(this).apply { text="↓"; textSize=22f; gravity=Gravity.CENTER; setTextColor(fg); background=rounded(surfaceIcon(),999f) },LinearLayout.LayoutParams(dp(42),dp(42)).apply { marginEnd=dp(11) })
                val labels=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
                labels.addView(TextView(this).apply { text=item.name; textSize=13f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg); maxLines=2 })
                labels.addView(TextView(this).apply { text=state(item)+(if(item.status==DownloadManager.STATUS_RUNNING) " · $percent%" else "")+(if(item.total>0) " · "+android.text.format.Formatter.formatFileSize(this@MainActivity,item.total) else ""); textSize=10f; setTextColor(muted); setPadding(0,dp(3),0,0) })
                line.addView(labels,LinearLayout.LayoutParams(0,-2,1f)); card.addView(line)
                if(item.status==DownloadManager.STATUS_RUNNING||item.status==DownloadManager.STATUS_PAUSED) {
                    card.addView(ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply { max=100; progress=percent; progressTintList=android.content.res.ColorStateList.valueOf(fg) },LinearLayout.LayoutParams(-1,dp(4)).apply { topMargin=dp(12) })
                }
                val actions=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.END; setPadding(0,dp(10),0,0) }
                fun action(name:String,run:()->Unit) { actions.addView(TextView(this).apply { text=name; textSize=10f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg); background=rippleSurface(surfaceChip(),999f); setPadding(dp(13),dp(8),dp(13),dp(8)); setOnClickListener { run() } },LinearLayout.LayoutParams(-2,-2).apply { marginStart=dp(7) }) }
                action("Open") {
                    try { val uri=manager.getUriForDownloadedFile(item.id); if(uri!=null) startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,contentResolver.getType(uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) else Toast.makeText(this,"File is not ready yet",Toast.LENGTH_SHORT).show() }
                    catch(_:Exception){ Toast.makeText(this,"No app can open this file",Toast.LENGTH_SHORT).show() }
                }
                action("Remove") { manager.remove(item.id); dialog.dismiss(); downloadsDialog() }
                card.addView(actions)
                list.addView(card,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(9) })
            }
        }
        listOf("All","Video","APK","Documents").forEach { filter ->
            val chip=TextView(this).apply {
                text=filter; textSize=10f; typeface=Typeface.DEFAULT_BOLD; gravity=Gravity.CENTER
                setPadding(dp(14),dp(9),dp(14),dp(9))
                background=rippleSurface(if(filter=="All") surfaceActive() else surfaceRaised(),999f)
                setTextColor(fg)
                setOnClickListener { selected=filter; render() }
            }
            chip.tag=filter
            filters.addView(chip,LinearLayout.LayoutParams(-2,-2).apply { marginEnd=dp(7) })
        }
        fun refreshFilters() {
            for(i in 0 until filters.childCount) {
                val v=filters.getChildAt(i) as TextView
                v.background=rippleSurface(if(v.tag==selected) surfaceActive() else surfaceRaised(),999f)
            }
        }
        for(i in 0 until filters.childCount) filters.getChildAt(i).setOnClickListener {
            selected=filters.getChildAt(i).tag as String; refreshFilters(); render()
        }
        page.addView(filters)
        page.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        search.addTextChangedListener(object:android.text.TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){render()}
            override fun afterTextChanged(s:android.text.Editable?){}
        })
        render()
        val footer=TextView(this).apply {
            text="OPEN SYSTEM DOWNLOADS"; textSize=10f; typeface=Typeface.DEFAULT_BOLD; gravity=Gravity.CENTER
            setTextColor(fg); setPadding(dp(16),dp(15),dp(16),dp(17))
            setOnClickListener { try { startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) } catch(_:Exception){ Toast.makeText(this@MainActivity,"Downloads unavailable",Toast.LENGTH_SHORT).show() } }
        }
        page.addView(footer)
        dialog.setContentView(page); dialog.show()
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent); setLayout(-1,-1); setGravity(Gravity.CENTER) }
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

    /**
     * Moves only website-owned fixed bottom navigation bars above EZ Browser's
     * floating dock. Pages without a qualifying fixed navigation element are untouched.
     * A MutationObserver re-checks late-rendered and dynamically replaced site navs.
     */
    private fun applyFloatingDockClearance(web: WebView) {
        val script = """
            (function() {
              if (window.__ezDockClearanceInstalled) return;
              window.__ezDockClearanceInstalled = true;
              const OFFSET = '84px';
              const selector = 'nav,[role="navigation"],ytd-mini-guide-renderer,ytd-app-bar, [data-testid*="bottom-nav"], [class*="bottom-nav"], [class*="bottomNav"]';
              function inspect() {
                const vh = window.innerHeight || document.documentElement.clientHeight;
                const vw = window.innerWidth || document.documentElement.clientWidth;
                document.querySelectorAll(selector).forEach(function(el) {
                  if (!el || !el.isConnected || el.getAttribute('data-ez-dock-clearance') === '1') return;
                  const st = getComputedStyle(el);
                  const r = el.getBoundingClientRect();
                  const fixed = st.position === 'fixed' || st.position === 'sticky';
                  const nearBottom = r.bottom >= vh - 12 && r.top > vh * 0.55;
                  const wide = r.width >= vw * 0.58;
                  const sensibleHeight = r.height >= 30 && r.height <= 190;
                  const hasNavContent = el.matches('nav,[role="navigation"],ytd-mini-guide-renderer') ||
                    !!el.querySelector('a,button,[role="tab"],[role="link"]');
                  if (fixed && nearBottom && wide && sensibleHeight && hasNavContent) {
                    if (!el.hasAttribute('data-ez-original-bottom')) {
                      el.setAttribute('data-ez-original-bottom', el.style.bottom || '');
                    }
                    el.style.setProperty('bottom', 'calc(' + OFFSET + ' + env(safe-area-inset-bottom, 0px))', 'important');
                    el.setAttribute('data-ez-dock-clearance', '1');
                  }
                });
              }
              let queued = false;
              function schedule() {
                if (queued) return;
                queued = true;
                requestAnimationFrame(function() { queued = false; inspect(); });
              }
              inspect();
              const observer = new MutationObserver(schedule);
              observer.observe(document.documentElement, {childList:true,subtree:true,attributes:true,attributeFilter:['class','style','role']});
              window.addEventListener('resize', schedule, {passive:true});
              window.addEventListener('scroll', schedule, {passive:true});
              setTimeout(inspect, 350);
              setTimeout(inspect, 1200);
            })();
        """.trimIndent()
        web.evaluateJavascript(script, null)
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

    private fun setChromeVisible(visible: Boolean) {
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
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(20))
            setBackground(rounded(surfaceHeader(), 30f))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "☰"; textSize = 23f; gravity = Gravity.CENTER
            setTextColor(fg); background = rippleSurface(surfaceRaised(), 999f)
        }, LinearLayout.LayoutParams(dp(46), dp(46)))
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12),0,0,0) }
        titleBox.addView(TextView(this).apply { text = "Menu"; textSize = 21f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
        titleBox.addView(TextView(this).apply { text = "Browser actions"; textSize = 11f; setTextColor(muted) })
        header.addView(titleBox, LinearLayout.LayoutParams(0,-2,1f))
        header.addView(TextView(this).apply {
            text = "×"; textSize = 25f; gravity = Gravity.CENTER; setTextColor(fg)
            background = rippleSurface(surfaceRaised(),999f)
            setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(dp(42),dp(42)))
        page.addView(header)
        data class Action(val title:String,val icon:Int,val run:()->Unit)
        val actions = listOf(
            Action("New Tab",R.drawable.ic_add){ addTab("ezflexz://home") },
            Action("Private Tab",R.drawable.ic_shield){ addTab(homePage,true) },
            Action("Branches",R.drawable.ic_branch){ workspaceDialog() },
            Action("Bookmarks",R.drawable.ic_bookmark){ showSaved("bookmarks","Bookmarks") },
            Action("History",R.drawable.ic_history){ showSaved("history","History") },
            Action("Downloads",R.drawable.ic_download){ downloadsDialog() },
            Action("Share",R.drawable.ic_share){ active()?.url?.let { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,it),"Share page")) } },
            Action("Find in Page",R.drawable.ic_search){ findOnPage() },
            Action("Split View",R.drawable.ic_split){ configureSplitView() }
        )
        val grid = android.widget.GridLayout(this).apply {
            columnCount = 3
            setPadding(0, dp(18), 0, dp(12))
        }
        actions.forEachIndexed { index, action ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true; isFocusable = true
                background = rippleSurface(Color.TRANSPARENT, 24f)
                setPadding(dp(4),dp(8),dp(4),dp(8))
                setOnClickListener { dialog.dismiss(); action.run() }
            }
            val circle=FrameLayout(this).apply {
                background=rounded(surfaceRaised(),999f); elevation=dp(4).toFloat()
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(action.icon); imageTintList=android.content.res.ColorStateList.valueOf(fg)
                    scaleType=ImageView.ScaleType.CENTER_INSIDE
                },FrameLayout.LayoutParams(dp(25),dp(25),Gravity.CENTER))
            }
            cell.addView(circle,LinearLayout.LayoutParams(dp(52),dp(52)))
            cell.addView(TextView(this).apply {
                text = action.title; textSize = 10f; gravity = Gravity.CENTER
                setTextColor(fg); maxLines = 2
                setPadding(0,dp(7),0,0)
            })
            grid.addView(cell, android.widget.GridLayout.LayoutParams(
                android.widget.GridLayout.spec(index/3,1f),
                android.widget.GridLayout.spec(index%3,1f)
            ).apply { width=0; height=dp(88) })
        }
        page.addView(grid)
        val settings = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = rippleSurface(surfaceRaised(),999f)
            setPadding(dp(16),dp(13),dp(16),dp(13))
            isClickable = true
            setOnClickListener { dialog.dismiss(); settingsDialog() }
        }
        settings.addView(TextView(this).apply { text="⚙"; textSize=20f; setTextColor(fg) })
        settings.addView(TextView(this).apply { text="Settings"; textSize=13f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg); setPadding(dp(12),0,0,0) },LinearLayout.LayoutParams(0,-2,1f))
        settings.addView(TextView(this).apply { text="›"; textSize=23f; setTextColor(muted) })
        page.addView(settings)
        dialog.setContentView(page)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((resources.displayMetrics.widthPixels * 0.88f).toInt(), -2)
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            setDimAmount(.48f)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        page.translationY = dp(30).toFloat()
        page.animate().translationY(0f).setDuration(180).start()
    }

    private fun sidePanelDialog() {
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18),dp(18),dp(18),dp(20))
            setBackground(rounded(surfaceHeader(),28f))
        }
        val header = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text="▣"; textSize=22f; gravity=Gravity.CENTER; setTextColor(fg)
            background=rippleSurface(surfaceRaised(),999f)
        },LinearLayout.LayoutParams(dp(46),dp(46)))
        val heading = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(12),0,0,0) }
        heading.addView(TextView(this).apply { text="Panel"; textSize=21f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg) })
        heading.addView(TextView(this).apply { text="Your browser hub"; textSize=11f; setTextColor(muted) })
        header.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
        header.addView(TextView(this).apply {
            text="×"; textSize=24f; gravity=Gravity.CENTER; setTextColor(fg)
            setOnClickListener { dialog.dismiss() }
        },LinearLayout.LayoutParams(dp(40),dp(42)))
        page.addView(header)
        fun row(icon:String,title:String,detail:String,action:()->Unit) {
            val item=LinearLayout(this).apply {
                orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(12),dp(12),dp(10),dp(12))
                background=rippleSurface(surfaceRaised(),18f)
                isClickable=true
                setOnClickListener { dialog.dismiss(); action() }
            }
            item.addView(TextView(this).apply { text=icon; textSize=21f; setTextColor(fg); gravity=Gravity.CENTER },LinearLayout.LayoutParams(dp(38),dp(38)))
            val labels=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(10),0,0,0) }
            labels.addView(TextView(this).apply { text=title; textSize=13f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg) })
            labels.addView(TextView(this).apply { text=detail; textSize=10f; setTextColor(muted); maxLines=1 })
            item.addView(labels,LinearLayout.LayoutParams(0,-2,1f))
            item.addView(TextView(this).apply { text="›"; textSize=22f; setTextColor(muted) })
            page.addView(item,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(5) })
        }
        page.addView(TextView(this).apply {
            text="YOUR LIBRARY"; textSize=10f; typeface=Typeface.DEFAULT_BOLD
            letterSpacing=.14f; setTextColor(muted); setPadding(dp(4),dp(18),0,dp(9))
        })
        row("♧","Bookmarks","Saved pages"){ showSaved("bookmarks","Bookmarks") }
        row("◷","History","Recently visited pages"){ showSaved("history","History") }
        row("↓","Downloads","Files and download progress"){ downloadsDialog() }
        row("▤","Reading list","Saved articles are not available yet"){ Toast.makeText(this,"Reading list is not available yet",Toast.LENGTH_SHORT).show() }
        page.addView(TextView(this).apply {
            text="RECENT ACTIVITY"; textSize=10f; typeface=Typeface.DEFAULT_BOLD
            letterSpacing=.14f; setTextColor(muted); setPadding(dp(4),dp(16),0,dp(9))
        })
        val recent = tabs.indices.filter { it != current && tabHome.getOrNull(it) != true }.takeLast(3).reversed()
        if (recent.isEmpty()) {
            page.addView(TextView(this).apply {
                text="Your recent pages will appear here."; textSize=11f; setTextColor(muted)
                background=rounded(surfaceRaised(),18f); setPadding(dp(14),dp(16),dp(14),dp(16))
            })
        } else recent.forEach { index ->
            val web=tabs[index]
            row("◉",web.title?.takeIf{it.isNotBlank()}?:web.url?:"Website",web.url?:""){ switchToTab(index) }
        }
        page.addView(TextView(this).apply {
            text="QUICK ACCESS"; textSize=10f; typeface=Typeface.DEFAULT_BOLD
            letterSpacing=.14f; setTextColor(muted); setPadding(dp(4),dp(16),0,dp(9))
        })
        val quick=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER }
        listOf("Google" to "https://google.com","YouTube" to "https://youtube.com","GitHub" to "https://github.com","ChatGPT" to "https://chatgpt.com").forEach { (name,url) ->
            val shortcut=FrameLayout(this).apply {
                background=rounded(surfaceRaised(),999f); elevation=dp(4).toFloat()
                isClickable=true; isFocusable=true
                setOnClickListener { dialog.dismiss(); if(tabs.isNotEmpty()){tabHome[current]=false;navigate(url)} }
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(shortcutIcon(name,url)); scaleType=ImageView.ScaleType.FIT_CENTER
                },FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER))
            }
            quick.addView(shortcut,LinearLayout.LayoutParams(0,dp(46),1f).apply { marginEnd=dp(7) })
        }
        page.addView(quick)
        val scroll=ScrollView(this).apply { isFillViewport=false; addView(page) }
        dialog.setContentView(scroll)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((resources.displayMetrics.widthPixels*.9f).toInt(),-1)
            setGravity(Gravity.END)
            setDimAmount(.46f)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        page.translationX=dp(24).toFloat()
        page.animate().translationX(0f).setDuration(180).start()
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

    private fun showSaved(key: String, title: String, historyAuthenticated: Boolean = false) {
        if (key == "history" && branchGuard.isProtected("history") && !historyAuthenticated) {
            unlockProtectedScope("history", "Unlock browsing history") {
                prefs.edit().putBoolean("history_lock_auto_cleared", false).apply()
                showSaved(key, title, true)
            }
            return
        }
        val dialog=android.app.Dialog(this)
        val page=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(background()) }
        val header=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(18),dp(16),dp(14),dp(12)) }
        val heading=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        val headingTitle=TextView(this).apply { text=title; textSize=23f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg) }
        val headingCount=TextView(this).apply { textSize=10f; setTextColor(muted) }
        heading.addView(headingTitle); heading.addView(headingCount)
        header.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
        if (key == "history") header.addView(TextView(this).apply {
            text = if (branchGuard.isProtected("history")) "LOCKED" else "LOCK"
            textSize = 9f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(fg); background = rippleSurface(surfaceChip(), 999f)
            setPadding(dp(11), dp(9), dp(11), dp(9))
            setOnClickListener { dialog.dismiss(); manageHistoryProtection() }
        }, LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(7) })
        header.addView(TextView(this).apply { text="×"; textSize=25f; gravity=Gravity.CENTER; setTextColor(fg); setOnClickListener { dialog.dismiss() } },LinearLayout.LayoutParams(dp(42),dp(42)))
        page.addView(header)
        val search=EditText(this).apply {
            hint=if(key=="bookmarks") "Search saved websites" else "Search browsing history"
            setHintTextColor(muted); setTextColor(fg); textSize=13f; isSingleLine = true
            background=rounded(surfaceRaised(),999f); setPadding(dp(16),dp(10),dp(16),dp(10))
        }
        page.addView(search,LinearLayout.LayoutParams(-1,dp(46)).apply { leftMargin=dp(16); rightMargin=dp(16); bottomMargin=dp(10) })
        val scroll=ScrollView(this)
        val list=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(16),dp(5),dp(16),dp(20)) }
        scroll.addView(list); page.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        fun values()=(prefs.getStringSet(key,emptySet())?:emptySet()).toList().reversed()
        fun render() {
            val all=values()
            headingCount.text="${all.size} saved items"
            list.removeAllViews()
            val query=search.text.toString().trim()
            val shown=all.filter { it.contains(query,true) }
            if(shown.isEmpty()) {
                list.addView(TextView(this).apply {
                    text=if(all.isEmpty()) if(key=="bookmarks") "No bookmarks yet\nSave a page from the browser menu to keep it here." else "No browsing history yet\nPages you visit will appear here." else "No matching pages"
                    textSize=13f; gravity=Gravity.CENTER; setTextColor(muted)
                    background=rounded(surfaceCard(),24f); setPadding(dp(22),dp(45),dp(22),dp(45))
                },LinearLayout.LayoutParams(-1,-2))
            }
            shown.forEach { url ->
                val uri=runCatching{Uri.parse(url)}.getOrNull()
                val card=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(12),dp(12),dp(9),dp(12)); background=rippleSurface(surfaceCard(),20f) }
                card.addView(TextView(this).apply {
                    text=if(key=="bookmarks") "◇" else "◷"; textSize=21f; gravity=Gravity.CENTER; setTextColor(fg)
                    background=rounded(surfaceIcon(),999f)
                },LinearLayout.LayoutParams(dp(40),dp(40)).apply { marginEnd=dp(10) })
                val labels=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
                labels.addView(TextView(this).apply { text=uri?.host?:url; textSize=13f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg); maxLines=1; ellipsize=android.text.TextUtils.TruncateAt.END })
                labels.addView(TextView(this).apply { text=url; textSize=9f; setTextColor(muted); maxLines=2; ellipsize=android.text.TextUtils.TruncateAt.END; setPadding(0,dp(3),0,0) })
                card.addView(labels,LinearLayout.LayoutParams(0,-2,1f))
                val actions=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER }
                val open=TextView(this).apply { text="OPEN"; textSize=9f; typeface=Typeface.DEFAULT_BOLD; setTextColor(fg); setPadding(dp(8),dp(7),dp(8),dp(7)); setOnClickListener { dialog.dismiss(); addTab(url) } }
                val remove=TextView(this).apply { text="REMOVE"; textSize=8f; typeface=Typeface.DEFAULT_BOLD; setTextColor(muted); setPadding(dp(8),dp(6),dp(8),dp(5)); setOnClickListener {
                    val updated=prefs.getStringSet(key,emptySet())?.toMutableSet()?:mutableSetOf()
                    updated.remove(url); prefs.edit().putStringSet(key,updated).apply(); render()
                } }
                actions.addView(open); actions.addView(remove)
                card.addView(actions)
                card.setOnClickListener { dialog.dismiss(); addTab(url) }
                list.addView(card,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(8) })
            }
        }
        search.addTextChangedListener(object:android.text.TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){render()}
            override fun afterTextChanged(s:android.text.Editable?){}
        })
        render()
        if(key=="bookmarks") {
            page.addView(TextView(this).apply {
                text="＋  ADD CURRENT PAGE"; textSize=10f; typeface=Typeface.DEFAULT_BOLD; gravity=Gravity.CENTER
                setTextColor(fg); setPadding(dp(14),dp(15),dp(14),dp(15))
                setOnClickListener { bookmark(); dialog.dismiss(); showSaved(key,title) }
            })
        }
        val footer=TextView(this).apply {
            text="CLEAR ALL"; textSize=10f; typeface=Typeface.DEFAULT_BOLD; gravity=Gravity.CENTER
            setTextColor(muted); setPadding(dp(16),dp(12),dp(16),dp(16))
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle("Clear $title?")
                    .setMessage("This cannot be undone.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Clear") { _,_ -> prefs.edit().remove(key).apply(); dialog.dismiss(); showSaved(key,title) }.show()
            }
        }
        page.addView(footer)
        dialog.setContentView(page); dialog.show()
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent); setLayout(-1,-1); setGravity(Gravity.CENTER) }
    }

    private fun profileId(name: String): String = "ezflexz_" + name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(32)

    private fun workspaceNames(): MutableSet<String> =
        (prefs.getStringSet("workspaces", setOf("Personal", "Work")) ?: setOf("Personal", "Work")).toMutableSet().apply {
            remove("Default")
            add("Personal")
            add("Work")
            prefs.edit().putStringSet("workspaces", this).apply()
        }

    private fun branchAvatar(name: String): Pair<Int, String> {
        val marks = listOf("✦", "◆", "◈", "⬡", "✧", "●", "▲", "✿", "⬢", "◉", "✺", "⌘")
        val colors = listOf("#6657A6", "#286B78", "#A45B42", "#536D45", "#8A4F78", "#52618F", "#8B713A", "#3F7770")
        val hash = name.lowercase().hashCode().let { if (it == Int.MIN_VALUE) 0 else kotlin.math.abs(it) }
        return Color.parseColor(colors[hash % colors.size]) to marks[(hash / colors.size) % marks.size]
    }

    private fun lockManagementPage() {
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(background()) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(18), dp(14), dp(14), dp(12)) }
        header.addView(TextView(this).apply { text = "‹"; textSize = 30f; setTextColor(fg); gravity = Gravity.CENTER; setOnClickListener { dialog.dismiss(); settingsDialog() } }, LinearLayout.LayoutParams(dp(42), dp(44)))
        header.addView(TextView(this).apply { text = "Lock management"; textSize = 21f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) }, LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(header)
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(24)) }
        fun section(title: String) { list.addView(TextView(this).apply { text = title.uppercase(); textSize = 10f; letterSpacing = 1f; typeface = Typeface.DEFAULT_BOLD; setTextColor(muted); setPadding(dp(4), dp(16), 0, dp(8)) }) }
        fun entry(label: String, detail: String, run: () -> Unit) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(15), dp(14), dp(15), dp(14)); background = rippleSurface(surfaceCard(), 18f); isClickable = true; setOnClickListener { run() } }
            row.addView(TextView(this).apply { text = label; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
            row.addView(TextView(this).apply { text = detail; textSize = 10f; setTextColor(muted); setPadding(0, dp(4), 0, 0) })
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        section("Branches")
        workspaceNames().sorted().forEach { name ->
            if (branchGuard.isProtected("branch:" + name)) entry(name, "Protected branch · select to remove lock") { removeBranchProtection(name); dialog.dismiss() }
        }
        section("Tabs")
        tabs.indices.forEach { index ->
            if (branchGuard.isProtected("tab:" + tabGuardIds[index])) {
                val label = tabs[index].title?.takeIf { it.isNotBlank() } ?: "Tab ${index + 1}"
                entry(label, "Protected tab · select to remove lock") { removeTabProtection(index); dialog.dismiss() }
            }
        }
        if ((0 until list.childCount).count { list.getChildAt(it) is LinearLayout } == 0) {
            list.addView(TextView(this).apply { text = "No protected branches or tabs."; textSize = 13f; setTextColor(muted); setPadding(dp(12), dp(20), dp(12), dp(20)) })
        }
        scroll.addView(list); page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(page); dialog.show()
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent); setLayout(-1, -1); setGravity(Gravity.CENTER) }
    }

    private fun workspaceDialog() {
        val multiProfileAvailable = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(background()) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(16), dp(16), dp(14)) }
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleBox.addView(TextView(this).apply { text = "Branches"; textSize = 23f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
        titleBox.addView(TextView(this).apply { text = "Separate spaces for different accounts"; textSize = 11f; setTextColor(muted) })
        header.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply { text = "＋"; textSize = 25f; gravity = Gravity.CENTER; setTextColor(accent); background = rippleSurface(surfaceSubtle(), 999f); setOnClickListener { dialog.dismiss(); createWorkspaceDialog() } }, LinearLayout.LayoutParams(dp(44), dp(44)))
        page.addView(header)
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(4), dp(16), dp(24)) }
        val names = workspaceNames().toList().sortedWith(compareBy<String> { it != "Personal" }.thenBy { it.lowercase() })
        names.forEach { name ->
            val scope = "branch:" + name
            val locked = branchGuard.isProtected(scope)
            val active = name == activeWorkspace
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(15), dp(16), dp(13)); background = rounded(if (active) surfaceActive() else surfaceCard(), 23f) }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(FrameLayout(this).apply {
                val avatar = branchAvatar(name)
                background = rounded(avatar.first, 999f)
                addView(TextView(this@MainActivity).apply { text = avatar.second; textSize = 19f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD }, FrameLayout.LayoutParams(-1, -1))
            }, LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(12) })
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(this).apply { text = name; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
            labels.addView(TextView(this).apply { text = when { active -> "Currently active"; else -> "Separate website sessions" }; textSize = 10f; setTextColor(muted); setPadding(0, dp(3), 0, 0) })
            row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(TextView(this).apply { text = if (locked) "🔒" else "›"; textSize = 20f; setTextColor(if (locked) fg else muted) })
            card.addView(row)
            val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(13), 0, 0) }
            fun action(label: String, run: () -> Unit) { controls.addView(TextView(this).apply { text = label; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg); gravity = Gravity.CENTER; setPadding(dp(12), dp(9), dp(12), dp(9)); background = rippleSurface(surfaceChip(), 999f); setOnClickListener { run() } }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(7) }) }
            action(if (active) "Active" else "Open") { dialog.dismiss(); switchWorkspace(name) }
            action(if (locked) "Protection" else "Lock branch") { dialog.dismiss(); configureBranchProtection(name) }
            card.addView(controls)
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(11) })
        }
        val note = TextView(this).apply {
            text = if (multiProfileAvailable)
                "Branches can use separate website profiles. PIN protection is enforced independently inside EZ Browser."
            else
                "This Android WebView lacks separate profiles, so website cookies and sessions may be shared. Branch PIN protection still works here."
            textSize = 10f; setTextColor(muted); setPadding(dp(5), dp(8), dp(5), dp(16))
        }
        list.addView(note)
        scroll.addView(list); page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(page); dialog.show()
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent); setLayout(-1, -1); setGravity(Gravity.CENTER) }
    }

    private fun switchWorkspace(name: String) {
        val scope = "branch:" + name
        fun openBranch() {
            activeWorkspace = name
            prefs.edit().putString("workspace_active", name).apply()
            addTab(homePage)
        }
        if (!branchGuard.isProtected(scope)) { openBranch(); return }
        unlockProtectedScope(scope, "Unlock branch · " + name) { openBranch() }
    }

    private fun configureBranchProtection(name: String) {
        configureProtection("branch:" + name, "Protect branch · " + name, "Branch protected") {
            // Move out of the newly protected branch immediately, including Personal.
            if (activeWorkspace.equals(name, true)) {
                val fallback = workspaceNames().firstOrNull {
                    !it.equals(name, true) && !branchGuard.isProtected("branch:" + it)
                } ?: "Open"
                if (fallback == "Open") prefs.edit().putStringSet("workspaces", workspaceNames().apply { add("Open") }).apply()
                activeWorkspace = fallback
                prefs.edit().putString("workspace_active", activeWorkspace).apply()
                addTab(homePage)
            }
        }
    }

    private fun removeBranchProtection(name: String) {
        val scope = "branch:" + name
        if (!branchGuard.isProtected(scope)) {
            Toast.makeText(this, "This branch is not protected", Toast.LENGTH_SHORT).show(); return
        }
        val digits=branchGuard.policy(scope)?.pinDigits ?: 4
        showEzPinKeypad("Remove branch protection","Enter this branch's EZ Browser PIN.",digits,"Remove"){ value ->
            runSecurityTask({branchGuard.disable(scope,value)}){ result ->
                if(result.getOrDefault(false)) Toast.makeText(this,"Branch protection removed",Toast.LENGTH_SHORT).show()
                else Toast.makeText(this,"Incorrect PIN",Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun createWorkspaceDialog() {
        val multiProfileAvailable = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(22), dp(22), dp(24)); setBackgroundColor(background()) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(TextView(this).apply { text = "New branch"; textSize = 23f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
        heading.addView(TextView(this).apply { text = "Create a separate browser identity"; textSize = 11f; setTextColor(muted) })
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply { text = "×"; textSize = 26f; gravity = Gravity.CENTER; setTextColor(muted); setOnClickListener { dialog.dismiss() } }, LinearLayout.LayoutParams(dp(40), dp(42)))
        page.addView(header)
        page.addView(TextView(this).apply { text = "BRANCH NAME"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 1f; setTextColor(accent); setPadding(dp(2), dp(28), 0, dp(8)) })
        val field = EditText(this).apply {
            hint = "e.g. Client work, Research, Personal projects"
            setTextColor(fg); setHintTextColor(muted); textSize = 14f; isSingleLine = true
            setPadding(dp(15), dp(14), dp(15), dp(14)); background = rounded(surfaceRaised(), 17f)
            filters = arrayOf(android.text.InputFilter.LengthFilter(40))
        }
        page.addView(field, LinearLayout.LayoutParams(-1, -2))
        page.addView(TextView(this).apply {
            text = if (multiProfileAvailable)
                "This branch can use an isolated website profile. Set its unique EZ Browser PIN after creating it."
            else
                "Branch PIN protection is available on this device, but website cookies and sessions may be shared."
            textSize = 11f; setTextColor(muted); setPadding(dp(2), dp(12), dp(2), dp(18))
        })
        val create = TextView(this).apply {
            text = "CREATE BRANCH"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); background = rippleSurface(accent, 999f); setPadding(dp(18), dp(15), dp(18), dp(15))
            isClickable = true; isFocusable = true
            setOnClickListener {
                val name = field.text.toString().trim()
                val names = workspaceNames()
                val duplicate = names.any { it.equals(name, true) }
                if (name.isBlank() || name.equals("Personal", true) || name.equals("Work", true) || duplicate) {
                    field.error = if (duplicate) "This branch already exists" else "Choose a different branch name"
                    return@setOnClickListener
                }
                names.add(name)
                prefs.edit().putStringSet("workspaces", names).putString("workspace_active", name).apply()
                activeWorkspace = name
                dialog.dismiss()
                addTab(homePage)
                Toast.makeText(this@MainActivity, "Branch created. Set its own PIN from Branches.", Toast.LENGTH_SHORT).show()
            }
        }
        page.addView(create, LinearLayout.LayoutParams(-1, -2))
        dialog.setContentView(page); dialog.show()
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent); setLayout(-1, -2); setGravity(Gravity.CENTER); setDimAmount(.55f) }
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
            setBackgroundColor(surfaceHeader())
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
            setTextColor(fg); gravity = Gravity.CENTER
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
                background = rounded(surfaceCard(), 24f)
                setPadding(dp(12), dp(4), dp(12), dp(4))
                content.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
            }
        }
        fun row(container: LinearLayout, title: String, detail: String, value: String = "", action: () -> Unit) {
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(7), dp(13), dp(7), dp(13))
                isClickable = true; isFocusable = true
                background = rounded(surfaceRaised(), 18f)
                setOnClickListener { action() }
            }
            val iconRes = when (title) {
                "Theme", "AMOLED black", "Accent colour", "Haptic feedback", "Navigation bars", "Customize layout", "Permissions" -> R.drawable.ic_settings
                "Text size", "Search engine", "Homepage", "Desktop site", "JavaScript" -> R.drawable.ic_globe
                "Workspace & branches" -> R.drawable.ic_branch
                "Privacy centre", "History lock", "Lock management" -> R.drawable.ic_shield
                "Downloads" -> R.drawable.ic_download
                else -> R.drawable.ic_settings
            }
            line.addView(FrameLayout(this).apply {
                background = rounded(surfaceSubtle(), 12f)
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(iconRes)
                    imageTintList = android.content.res.ColorStateList.valueOf(fg)
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                    setPadding(dp(9), dp(9), dp(9), dp(9))
                    contentDescription = "$title icon"
                }, FrameLayout.LayoutParams(-1, -1))
            }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(11) })
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(this).apply { text = title; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
            labels.addView(TextView(this).apply { text = detail; textSize = 10f; setTextColor(muted); setPadding(0, dp(3), 0, 0) })
            line.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            if (value.isNotBlank()) line.addView(TextView(this).apply {
                text = value; textSize = 11f; setTextColor(fg); gravity = Gravity.CENTER
                maxWidth = dp(116); setPadding(dp(8), dp(6), dp(8), dp(6))
                background = rounded(surfaceSubtle(), 999f)
            })
            line.addView(TextView(this).apply { text = "›"; textSize = 23f; setTextColor(muted); setPadding(dp(8), 0, 0, 0) })
            container.addView(line)
            container.addView(View(this).apply { setBackgroundColor(if (isDark) Color.parseColor("#333333") else Color.parseColor("#DDDDDD")) }, LinearLayout.LayoutParams(-1, dp(1)))
        }

        var appearance = group("Appearance", "Control the browser's look and reading comfort.")
        row(appearance, "Theme", "Choose dark or light appearance", if (isDark) "Dark" else "Light") {
            AlertDialog.Builder(this).setTitle("Appearance")
                .setSingleChoiceItems(arrayOf("Dark", "Light"), if (isDark) 0 else 1) { d, n ->
                    isDark = n == 0; prefs.edit().putBoolean("dark", isDark).apply(); d.dismiss(); dialog.dismiss(); recreate()
                }.setNegativeButton("Cancel", null).show()
        }
        row(appearance, "AMOLED black", "Use a deeper black browser surface", if (prefs.getBoolean("amoled", false)) "On" else "Off") {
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
        row(controls, "Customize layout", "Rearrange navigation and homepage shortcuts", "Edit") {
            AlertDialog.Builder(this).setTitle("Customize your layout")
                .setMessage("On the browser's bottom navigation bar or homepage shortcut dock, long-press an item, then drag it onto another item to change its position. Your order is saved automatically. Reset restores the original order.")
                .setNeutralButton("Reset layout") { _, _ ->
                    prefs.edit().remove("navigation_order").remove("home_dock_order").apply()
                    dialog.dismiss(); recreate()
                }
                .setPositiveButton("Got it", null).show()
        }
        row(controls, "Haptic feedback", "Touch feedback preference", if (prefs.getBoolean("haptics", true)) "On" else "Off") {
            val enabled = !prefs.getBoolean("haptics", true)
            prefs.edit().putBoolean("haptics", enabled).apply()
            dialog.dismiss(); settingsDialog()
        }
        row(controls, "Workspace & branches", "Manage separate browser profiles", activeWorkspace) { dialog.dismiss(); workspaceDialog() }
        row(controls, "Navigation bars", "Show or hide browser toolbars", if (chromeVisible) "Visible" else "Hidden") {
            dialog.dismiss(); setChromeVisible(!chromeVisible)
        }

        val privacy = group("Privacy & data", "Review stored browsing data and privacy options.")
        row(privacy, "History lock", "Protect browsing history with an EZ Browser PIN", if (branchGuard.isProtected("history")) "On" else "Off") { dialog.dismiss(); manageHistoryProtection() }
        row(privacy, "Lock management", "Choose a branch or tab to remove its PIN lock", "Manage") { dialog.dismiss(); lockManagementPage() }
        row(privacy, "Privacy centre", "Clear history, cookies and cache", "Open") { dialog.dismiss(); privacyDialog() }
        row(privacy, "Downloads", "View downloaded files and status", "Open") { dialog.dismiss(); downloadsDialog() }
        row(privacy, "Permissions", "Manage camera and microphone access for EZ Browser", "Manage") {
            dialog.dismiss()
            val settingsIntent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + packageName))
            try { startActivity(settingsIntent) }
            catch (_: Exception) {
                AlertDialog.Builder(this).setTitle("App permissions")
                    .setMessage("Open Android Settings → Apps → EZ Browser → Permissions to review camera and microphone access.")
                    .setPositiveButton("OK", null).show()
            }
        }
        content.addView(TextView(this).apply {
            text = "ABOUT EZ BROWSER"; textSize = 9f; setTextColor(muted)
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(8))
            setOnClickListener { dialog.dismiss(); aboutDialog() }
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
        val dialog = android.app.Dialog(this)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(background()) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(18), dp(14), dp(14), dp(12)) }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(TextView(this).apply { text = "Privacy centre"; textSize = 22f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg) })
        heading.addView(TextView(this).apply { text = "Manage locally stored browser data"; textSize = 10f; setTextColor(muted) })
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply { text = "×"; textSize = 26f; gravity = Gravity.CENTER; setTextColor(muted); setOnClickListener { dialog.dismiss() } }, LinearLayout.LayoutParams(dp(42), dp(42)))
        page.addView(header)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(22)) }
        fun action(title: String, detail: String, warning: Boolean = false, run: () -> Unit) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(14), dp(12), dp(14)); background = rounded(surfaceCard(), 20f); isClickable = true; isFocusable = true }
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(this).apply { text = title; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(if (warning) Color.parseColor("#FFAAAA") else fg) })
            labels.addView(TextView(this).apply { text = detail; textSize = 10f; setTextColor(muted); setPadding(0, dp(4), 0, 0) })
            row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(TextView(this).apply { text = "›"; textSize = 22f; setTextColor(muted) })
            row.setOnClickListener { run() }
            content.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        action("Clear browsing history", "Remove saved website visits", true) {
            AlertDialog.Builder(this).setTitle("Clear browsing history?").setMessage("This removes the locally saved history list.").setNegativeButton("Cancel", null).setPositiveButton("Clear") { _, _ -> prefs.edit().remove("history").apply(); Toast.makeText(this, "Browsing history cleared", Toast.LENGTH_SHORT).show(); dialog.dismiss() }.show()
        }
        action("Clear cookies & site data", "Sign out of websites in the shared WebView profile", true) {
            AlertDialog.Builder(this).setTitle("Clear cookies and site data?").setMessage("Websites may sign you out. This affects the shared WebView profile; separately isolated workspace profiles may have their own data.").setNegativeButton("Cancel", null).setPositiveButton("Clear") { _, _ -> CookieManager.getInstance().removeAllCookies { CookieManager.getInstance().flush(); Toast.makeText(this, "Cookie removal requested", Toast.LENGTH_SHORT).show() }; dialog.dismiss() }.show()
        }
        action("Clear cached files", "Remove cached website resources", true) {
            AlertDialog.Builder(this).setTitle("Clear cache?").setMessage("Websites may load more slowly the next time you visit.").setNegativeButton("Cancel", null).setPositiveButton("Clear") { _, _ -> tabs.forEach { it.clearCache(true) }; Toast.makeText(this, "Cache cleared", Toast.LENGTH_SHORT).show(); dialog.dismiss() }.show()
        }
        action("Open private tab", "Open a tab with cache disabled", false) {
            dialog.dismiss()
            Toast.makeText(this, "Private tabs disable cache, but may still share cookies and site data on this WebView version.", Toast.LENGTH_LONG).show()
            addTab(homePage, true)
        }
        content.addView(TextView(this).apply { text = "Privacy note: private-tab cache settings alone do not guarantee cookie, storage, network or identity isolation. Do not treat this mode as anonymity or a complete private-browsing guarantee."; textSize = 10f; setTextColor(muted); setPadding(dp(4), dp(12), dp(4), dp(8)) })
        page.addView(content)
        dialog.setContentView(page); dialog.show()
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent); setLayout(-1, -1); setGravity(Gravity.CENTER) }
    }

    private fun exitWebsiteFullscreen() {
        val custom = fullscreenCustomView ?: return
        fullscreenCustomView = null
        setContentView(root)
        root.visibility = View.VISIBLE
        (custom.parent as? ViewGroup)?.removeView(custom)
        fullscreenCustomViewCallback?.onCustomViewHidden()
        fullscreenCustomViewCallback = null
        window.decorView.systemUiVisibility = if (isDark) 0 else
            (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.show(WindowInsets.Type.systemBars())
        }
        setChromeVisible(true)
        root.requestApplyInsets()
    }

    private fun handleSystemBack() {
        if (fullscreenCustomView != null) { exitWebsiteFullscreen(); return }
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
        tabs.toList().forEach { web ->
            try { web.stopLoading() } catch (_: Exception) { }
            try { web.destroy() } catch (_: Exception) { }
        }
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = null
        pendingWebPermission?.deny()
        pendingWebPermission = null
        securityExecutor.shutdown()
        tabs.clear()
        tabPrivate.clear()
        tabHome.clear()
        tabGuardIds.clear()
        tabWorkspaces.clear()
        super.onDestroy()
    }

    private fun Boolean?.orFalse(): Boolean = this ?: false
}