package com.nexoracloud.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.cloud.DropboxAuthManager
import com.nexoracloud.app.data.cloud.GitHubAuthManager
import com.nexoracloud.app.data.cloud.GoogleAuthManager
import com.nexoracloud.app.ui.theme.NexoraTheme
import com.nexoracloud.app.util.AppIdentityManager
import com.nexoracloud.app.util.ShortcutNavigationBus
import com.nexoracloud.app.util.ToastEngine
import kotlinx.coroutines.launch

/** FragmentActivity (bukan ComponentActivity biasa) karena BiometricPrompt membutuhkannya. */
class MainActivity : FragmentActivity() {
    private lateinit var settings: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        settings = SettingsStore.getCached(applicationContext)
        AppIdentityManager.applyWindowSecurity(this, settings.bool(SettingsStore.KEY_PRIVACY_FLAG_SECURE, false))
        handleOAuthIntent(intent)
        handleShareIntent(intent)
        handleShortcutIntent(intent)
        handleNotifRouteIntent(intent)
        handleActionDeepLinkIntent(intent)
        setContent {
            NexoraTheme(settings) {
                NexoraApp(settings)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
        handleShareIntent(intent)
        handleShortcutIntent(intent)
        handleNotifRouteIntent(intent)
        handleActionDeepLinkIntent(intent)
    }

    private fun handleNotifRouteIntent(intent: Intent?) {
        val route = intent?.getStringExtra(ToastEngine.EXTRA_NAV_ROUTE)?.trim().orEmpty()
        if (route.isEmpty()) return
        intent?.removeExtra(ToastEngine.EXTRA_NAV_ROUTE)
        when (route) {
            "transfers" -> ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_TRANSFERS)
            "sync_scan" -> ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_SYNC_SCAN)
            "search" -> ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_SEARCH)
        }
    }

    private fun handleShortcutIntent(intent: Intent?) {
        val act = intent?.action ?: return
        if (act == ShortcutNavigationBus.ACTION_SYNC_SCAN ||
            act == ShortcutNavigationBus.ACTION_SEARCH ||
            act == ShortcutNavigationBus.ACTION_TRANSFERS ||
            act == ShortcutNavigationBus.ACTION_BERESIN ||
            act == ShortcutNavigationBus.ACTION_QUICK_UPLOAD
        ) {
            ShortcutNavigationBus.emit(act)
            intent.action = Intent.ACTION_MAIN
        }
    }

    private fun handleActionDeepLinkIntent(intent: Intent?) {
        if (intent == null) return
        val data = intent.data
        if (data != null && data.scheme.equals("nexora", ignoreCase = true) && data.host.equals("action", ignoreCase = true)) {
            val type = data.getQueryParameter("type") ?: intent.getStringExtra("type")
            val target = (data.getQueryParameter("target")
                ?: data.getQueryParameter("feature")
                ?: data.getQueryParameter("query")
                ?: intent.getStringExtra("feature")
                ?: intent.getStringExtra("query")).orEmpty().trim().lowercase()
            intent.data = null
            intent.removeExtra("feature")
            intent.removeExtra("query")
            when (type?.lowercase()) {
                "audit" -> ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_SYNC_SCAN)
                "search", "cari", "find" -> ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_SEARCH)
                "open", "buka" -> when (target) {
                    "audit", "scan", "pindai" -> ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_SYNC_SCAN)
                    "cloud", "awan", "drive", "telegram" -> ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_SEARCH)
                }
            }
            return
        }

        val extraFeature = intent.getStringExtra("feature")?.trim()?.lowercase()
        val extraQuery = intent.getStringExtra("query")
        when {
            !extraFeature.isNullOrBlank() -> {
                intent.removeExtra("feature")
                when (extraFeature) {
                    "audit", "scan", "pindai" -> ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_SYNC_SCAN)
                    "cloud", "awan", "drive", "telegram" -> ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_SEARCH)
                }
            }
            !extraQuery.isNullOrBlank() -> {
                intent.removeExtra("query")
                ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_SEARCH)
            }
        }
    }

    private fun handleShareIntent(intent: Intent?) {
        val act = intent?.action ?: return
        if (act != Intent.ACTION_SEND && act != Intent.ACTION_SEND_MULTIPLE) return
        val copy = Intent(intent)
        intent.action = Intent.ACTION_MAIN
        lifecycleScope.launch {
            com.nexoracloud.app.share.QuickShareBus.ingestIntent(applicationContext, copy)
        }
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        val googleCustomScheme = runCatching { Uri.parse(settings.str("google_redirect_uri")).scheme }.getOrNull()
        val ghCustomScheme = runCatching { Uri.parse(settings.str("gh_redirect_uri")).scheme }.getOrNull()
        val dbCustomScheme = runCatching { Uri.parse(settings.str("dropbox_redirect_uri")).scheme }.getOrNull()

        val matchesScheme = data.scheme == "com.nexoracloud.app" ||
            (!googleCustomScheme.isNullOrBlank() && data.scheme == googleCustomScheme) ||
            (!ghCustomScheme.isNullOrBlank() && data.scheme == ghCustomScheme) ||
            (!dbCustomScheme.isNullOrBlank() && data.scheme == dbCustomScheme)
        val hasOAuthParams = data.getQueryParameter("code") != null || data.getQueryParameter("error") != null
        if (!matchesScheme || !hasOAuthParams) return

        intent.data = null
        val full = data.toString()
        val isGitHub = data.host == "githuboauth" ||
            data.path?.startsWith("/githuboauth") == true ||
            (settings.str("gh_redirect_uri").isNotBlank() && full.startsWith(settings.str("gh_redirect_uri")))
        val isDropbox = data.host == "dropboxoauth" ||
            data.path?.startsWith("/dropboxoauth") == true ||
            (settings.str("dropbox_redirect_uri").isNotBlank() && full.startsWith(settings.str("dropbox_redirect_uri")))

        lifecycleScope.launch {
            when {
                isGitHub -> {
                    val res = GitHubAuthManager.handleRedirectUri(applicationContext, settings, data)
                    if (res != null) {
                        Toast.makeText(applicationContext, res.message, Toast.LENGTH_LONG).show()
                    }
                }
                isDropbox -> {
                    val res = DropboxAuthManager.handleRedirectUri(applicationContext, settings, data)
                    if (res != null) {
                        Toast.makeText(applicationContext, res.message, Toast.LENGTH_LONG).show()
                    }
                }
                else -> {
                    val res = GoogleAuthManager.handleRedirectUri(applicationContext, settings, data)
                    if (res != null) {
                        Toast.makeText(applicationContext, res.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }
}
