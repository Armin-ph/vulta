package com.vulta.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vulta.app.data.prefs.AppLanguage
import com.vulta.app.data.prefs.AppSettings
import com.vulta.app.data.prefs.ThemeMode
import com.vulta.app.ui.nav.AppRoot
import com.vulta.app.ui.theme.VultaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * تنها Activity اپ (به‌جز VaultUnlockActivity در فاز ۸ برای Autofill).
 *
 * وظایف این کلاس فقط سه چیز است:
 *  ۱. اعمال FLAG_SECURE (جلوگیری از اسکرین‌شات و تصویر در Recents)
 *  ۲. خواندن تنظیمات (تم/زبان) و ساخت تم Compose
 *  ۳. میزبانی AppRoot
 *
 * هیچ منطق تجاری یا رمزنگاری اینجا نیست.
 */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        applySecureFlag(enabled = true)
        enableEdgeToEdge()

        val graph = (application as VultaApplication).graph

        setContent {
            val settings by graph.settingsStore.settings
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            ApplyLanguageEffect(settings.language)
            SystemBarsEffect(darkTheme = darkTheme)

            // منع اسکرین‌شات انتخاب کاربر است (پیش‌فرض روشن) → هر تغییر زنده اعمال می‌شود.
            LaunchedEffect(settings.blockScreenshots) {
                applySecureFlag(settings.blockScreenshots)
            }

            VultaTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = VultaTheme.colors.bg
                ) {
                    AppRoot(
                        graph = graph,
                        settings = settings,
                        onThemeChange = { mode ->
                            graph.appScope.launchQuietly { graph.settingsStore.setThemeMode(mode) }
                        },
                        onLanguageChange = { language ->
                            graph.appScope.launchQuietly { graph.settingsStore.setLanguage(language) }
                        },
                        onAutofillEnabledChange = { enabled ->
                            graph.appScope.launchQuietly {
                                graph.settingsStore.setAutofillEnabled(enabled)
                            }
                        },
                        onLockAfterAutofillChange = { enabled ->
                            graph.appScope.launchQuietly {
                                graph.settingsStore.setLockAfterAutofill(enabled)
                            }
                        },
                        onUpdateCheckEnabledChange = { enabled ->
                            graph.appScope.launchQuietly {
                                graph.settingsStore.setUpdateCheckEnabled(enabled)
                            }
                        },
                        onBlockScreenshotsChange = { enabled ->
                            graph.appScope.launchQuietly {
                                graph.settingsStore.setBlockScreenshots(enabled)
                            }
                        }
                    )
                }
            }
        }
    }

    /**
     * FLAG_SECURE را بر اساس انتخاب کاربر در تنظیمات روشن/خاموش می‌کند.
     * پیش‌فرض روشن است؛ در API 33+ وضعیت پیش‌نمایش Recents هم هماهنگ می‌شود.
     */
    private fun applySecureFlag(enabled: Boolean) {
        if (enabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(enabled)
        }
    }
}

/**
 * زبان انتخاب‌شده کاربر را روی AppCompat اعمال می‌کند.
 * روی API < 33 با backport کار می‌کند (سرویس autoStoreLocales در Manifest).
 */
@Composable
private fun ApplyLanguageEffect(language: AppLanguage) {
    LaunchedEffect(language) {
        val tags = when (language) {
            AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList()
            AppLanguage.FA -> LocaleListCompat.forLanguageTags("fa")
            AppLanguage.EN -> LocaleListCompat.forLanguageTags("en")
        }
        if (AppCompatDelegate.getApplicationLocales() != tags) {
            AppCompatDelegate.setApplicationLocales(tags)
        }
    }
}

/** روشن/خاموش کردن آیکون‌های نوار وضعیت و ناوبری بر اساس تم. */
@Composable
private fun SystemBarsEffect(darkTheme: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return

    DisposableEffect(darkTheme, view) {
        val window = view.context.findActivity()?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
        onDispose { }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** اجرای بی‌صدا در اسکوپ برنامه؛ خطای نوشتن تنظیمات نباید اپ را ببندد. */
private fun CoroutineScope.launchQuietly(block: suspend () -> Unit) {
    launch(Dispatchers.IO) {
        runCatching { block() }
    }
}
