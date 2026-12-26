package com.vulta.app.ui.nav

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vulta.app.R
import com.vulta.app.BuildConfig
import com.vulta.app.core.session.SessionState
import com.vulta.app.data.backup.BackupScheduler
import com.vulta.app.data.model.ItemType
import com.vulta.app.data.prefs.AppLanguage
import com.vulta.app.data.prefs.AppSettings
import com.vulta.app.data.prefs.ThemeMode
import com.vulta.app.di.AppGraph
import com.vulta.app.ui.components.BottomTab
import com.vulta.app.ui.components.TabRoute
import com.vulta.app.ui.components.VultaBottomBar
import com.vulta.app.ui.screens.categories.CategoriesScreen
import com.vulta.app.ui.screens.backup.BackupScreen
import com.vulta.app.ui.screens.home.HomeScreen
import com.vulta.app.ui.screens.item.ItemDetailScreen
import com.vulta.app.ui.screens.item.ItemEditorScreen
import com.vulta.app.ui.screens.security.SecurityCenterScreen
import com.vulta.app.ui.screens.settings.SettingsScreen
import com.vulta.app.ui.screens.settings.UpdateSheet
import com.vulta.app.ui.screens.settings.UpdateViewModel
import com.vulta.app.ui.screens.settings.WhatsNewSheet
import com.vulta.app.ui.screens.setup.SetupFlowScreen
import com.vulta.app.ui.screens.splash.SplashScreen
import com.vulta.app.ui.screens.tools.ToolsScreen
import com.vulta.app.ui.screens.tools.generator.PasswordGeneratorScreen
import com.vulta.app.ui.screens.tools.totp.AuthenticatorScreen
import com.vulta.app.ui.screens.trash.TrashScreen
import com.vulta.app.ui.screens.unlock.UnlockScreen
import com.vulta.app.ui.screens.vault.VaultScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay

/** مقصدهای ریشه — تنها جایی که «کدام صفحه» تصمیم گرفته می‌شود. */
private enum class RootDestination { SPLASH, SETUP, UNLOCK, HOME }

/**
 * ریشه‌ی ناوبری.
 *
 * تصمیم بر پایه‌ی سه منبع:
 *  • اسپلش تمام شد؟
 *  • گاوصندوق ساخته شده؟ (`KeyManager.hasVault`)
 *  • نشست باز است؟ (`VaultSession.state`)
 *
 * HOME فقط با نشست باز رندر می‌شود — قفل خودکار هر لحظه می‌تواند آن را به
 * UNLOCK برگرداند بدون دست‌کاری دستی.
 */
@Composable
fun AppRoot(
    graph: AppGraph,
    settings: AppSettings,
    onThemeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onAutofillEnabledChange: (Boolean) -> Unit,
    onLockAfterAutofillChange: (Boolean) -> Unit,
    onUpdateCheckEnabledChange: (Boolean) -> Unit,
    onBlockScreenshotsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSplash by remember { mutableStateOf(true) }
    var hasVault by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        hasVault = graph.keyManager.hasVault()
        delay(SPLASH_DURATION_MS)
        showSplash = false
    }

    val sessionState by graph.vaultSession.state.collectAsStateWithLifecycle()

    // بررسی خودکار به‌روزرسانی — فقط اگر در تنظیمات فعال شده باشد و گاوصندوق باز باشد.
    // همان ViewModel مشترک با SettingsScreen؛ autoCheckOnce در هر عمرِ ViewModel فقط یک بار می‌زند.
    val updateVm: UpdateViewModel = viewModel()
    val updateUi by updateVm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(settings.updateCheckEnabled, sessionState) {
        if (settings.updateCheckEnabled && sessionState is SessionState.Unlocked) {
            updateVm.autoCheckOnce()
        }
    }

    // فاز ۹: بعد از هر باز شدن موفق، اگر بکاپ خودکار سررسید شده باشد اجرا شود.
    val context = LocalContext.current
    LaunchedEffect(sessionState) {
        if (sessionState is SessionState.Unlocked) {
            BackupScheduler.runAfterUnlock(context)
        }
    }

    val destination = when {
        showSplash || hasVault == null -> RootDestination.SPLASH
        hasVault == false -> RootDestination.SETUP
        sessionState is SessionState.Unlocked -> RootDestination.HOME
        else -> RootDestination.UNLOCK
    }

    Crossfade(
        targetState = destination,
        animationSpec = tween(durationMillis = 260),
        label = "root_transition"
    ) { dest ->
        when (dest) {
            RootDestination.SPLASH -> SplashScreen(modifier = modifier)

            RootDestination.SETUP -> SetupFlowScreen(
                onFinished = { hasVault = true },
                modifier = modifier
            )

            RootDestination.UNLOCK -> UnlockScreen(modifier = modifier)

            RootDestination.HOME -> MainShell(
                settings = settings,
                onThemeChange = onThemeChange,
                onLanguageChange = onLanguageChange,
                onAutofillEnabledChange = onAutofillEnabledChange,
                onLockAfterAutofillChange = onLockAfterAutofillChange,
                onLockNow = { graph.lockController.lockNow() },
                onUpdateCheckEnabledChange = onUpdateCheckEnabledChange,
                onBlockScreenshotsChange = onBlockScreenshotsChange,
                modifier = modifier
            )
        }
    }

    // شیت «نسخهٔ جدید» — از بررسی خودکار یا دستی؛ روی هر صفحه‌ای که باشیم.
    // فقط در حالت باز (HOME) نشان داده می‌شود تا روی صفحهٔ قفل نیفتد.
    if (destination == RootDestination.HOME) {
        updateUi.release?.let { release ->
            UpdateSheet(
                release = release,
                download = updateUi.download,
                needsInstallPermission = updateUi.needsInstallPermission,
                onDownload = updateVm::startDownload,
                onInstall = updateVm::installUpdate,
                onDismiss = updateVm::dismissRelease
            )
        }
    }

    // «تازه‌ها» — اولین اجرا پس از نصب نسخهٔ جدید؛ فقط وقتی گاوصندوق باز است.
    LaunchedEffect(destination) {
        if (destination == RootDestination.HOME) {
            updateVm.checkWhatsNewIfNeeded(BuildConfig.VERSION_NAME)
        }
    }
    if (destination == RootDestination.HOME) {
        updateUi.whatsNew?.let { release ->
            WhatsNewSheet(release = release, onDismiss = updateVm::dismissWhatsNew)
        }
    }
}

/**
 * پوسته‌ی چهار تب + پشته‌ی مسیرهای تب گاوصندوق.
 *
 * به‌جای Navigation Compose (که در این پروژه استفاده نمی‌شود) یک «مسیر جاری»
 * نگه می‌داریم: `null` یعنی لیست، وگرنه یکی از [VaultRoute]ها. Back همیشه یک
 * پله بالا می‌رود، از Detail به لیست، و از لیست به تب خانه.
 */
@Composable
private fun MainShell(
    settings: AppSettings,
    onThemeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onAutofillEnabledChange: (Boolean) -> Unit,
    onLockAfterAutofillChange: (Boolean) -> Unit,
    onUpdateCheckEnabledChange: (Boolean) -> Unit,
    onBlockScreenshotsChange: (Boolean) -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by rememberSaveable { mutableStateOf(TabRoute.HOME) }
    var routeKey by rememberSaveable { mutableStateOf<String?>(null) }
    val route = VaultRoute.fromKey(routeKey)
    val colors = com.vulta.app.ui.theme.VultaTheme.colors

    /**
     * رمز پیش‌پر از سازندهٔ رمز — عمداً `remember` (نه `rememberSaveable`):
     * راز نباید در Bundle/onSaveInstanceState برود.
     */
    var editorPrefill by remember { mutableStateOf<String?>(null) }

    val tabs = listOf(
        BottomTab(
            route = TabRoute.HOME,
            label = stringResource(R.string.tab_home),
            icon = Icons.Outlined.Home,
            activeIcon = Icons.Rounded.Home
        ),
        BottomTab(
            route = TabRoute.VAULT,
            label = stringResource(R.string.tab_vault),
            icon = Icons.Outlined.Shield,
            activeIcon = Icons.Rounded.Shield
        ),
        BottomTab(
            route = TabRoute.TOOLS,
            label = stringResource(R.string.tab_tools),
            icon = Icons.Outlined.Star,
            activeIcon = Icons.Rounded.Star
        ),
        BottomTab(
            route = TabRoute.SETTINGS,
            label = stringResource(R.string.tab_settings),
            icon = Icons.Outlined.Settings,
            activeIcon = Icons.Rounded.Settings
        )
    )

    // Back: صفحه‌ی تودرتو → ریشه؛ تب غیرخانه → خانه؛ در غیر این صورت خروج سیستم
    BackHandler(enabled = route != null || tab != TabRoute.HOME) {
        if (route != null) {
            routeKey = null
            editorPrefill = null
        } else {
            tab = TabRoute.HOME
        }
    }

    Column(modifier = modifier.fillMaxSize().background(colors.bg)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // صفحه‌های تودرتو بالای تب‌ها می‌آیند (نوار پایین مخفی می‌شود)
            if (route != null) {
                Crossfade(
                    targetState = route,
                    animationSpec = tween(durationMillis = 180),
                    label = "vault_route"
                ) { current ->
                    when (current) {
                        is VaultRoute.Detail -> ItemDetailScreen(
                            itemId = current.itemId,
                            onBack = { routeKey = null },
                            onEdit = {
                                routeKey = VaultRoute.Editor(current.itemId, ItemType.WEBSITE)
                                    .toKey()
                            },
                            onDeleted = { routeKey = null }
                        )

                        is VaultRoute.Editor -> ItemEditorScreen(
                            itemId = current.itemId,
                            initialType = current.type,
                            initialPassword = if (current.itemId == null) editorPrefill else null,
                            onClose = {
                                routeKey = null
                                editorPrefill = null
                            },
                            onSaved = { savedId ->
                                // رمز پیش‌پر مصرف شده؛ پاک می‌شود
                                editorPrefill = null
                                routeKey = VaultRoute.Detail(savedId).toKey()
                            }
                        )

                        VaultRoute.Categories -> CategoriesScreen(onBack = { routeKey = null })

                        VaultRoute.Trash -> TrashScreen(onBack = { routeKey = null })

                        VaultRoute.Generator -> PasswordGeneratorScreen(
                            onBack = { routeKey = null },
                            onUseInItem = { value ->
                                // «استفاده در آیتم» = فرم جدید با رمز پرشده
                                editorPrefill = value
                                routeKey = VaultRoute.Editor(null, ItemType.WEBSITE).toKey()
                            },
                            onSaveInVault = { value ->
                                editorPrefill = value
                                routeKey = VaultRoute.Editor(null, ItemType.WEBSITE).toKey()
                            }
                        )

                        VaultRoute.Authenticator -> AuthenticatorScreen(
                            onBack = { routeKey = null }
                        )

                        VaultRoute.Security -> SecurityCenterScreen(
                            onBack = { routeKey = null },
                            onOpenItem = { id ->
                                routeKey = VaultRoute.Detail(id).toKey()
                            },
                            onOpenVault = {
                                routeKey = null
                                tab = TabRoute.VAULT
                            }
                        )

                        VaultRoute.Backup -> BackupScreen(onBack = { routeKey = null })
                    }
                }
                return@Column
            }

            Crossfade(
                targetState = tab,
                animationSpec = tween(durationMillis = 180),
                label = "tab_transition"
            ) { current ->
                when (current) {
                    TabRoute.HOME -> HomeScreen(
                        onOpenVault = { tab = TabRoute.VAULT },
                        onOpenTools = { tab = TabRoute.TOOLS },
                        onOpenSettings = { tab = TabRoute.SETTINGS },
                        onOpenSecurity = { routeKey = VaultRoute.Security.toKey() },
                        onOpenBackup = { routeKey = VaultRoute.Backup.toKey() },
                        onOpenAuthenticator = { routeKey = VaultRoute.Authenticator.toKey() },
                        onLockNow = onLockNow
                    )

                    TabRoute.VAULT -> VaultScreen(
                        onOpenItem = { id -> routeKey = VaultRoute.Detail(id).toKey() },
                        onEditItem = { id ->
                            routeKey = VaultRoute.Editor(id, ItemType.WEBSITE).toKey()
                        },
                        onAddItem = {
                            routeKey = VaultRoute.Editor(null, ItemType.WEBSITE).toKey()
                        }
                    )

                    TabRoute.TOOLS -> ToolsScreen(
                        onOpenCategories = { routeKey = VaultRoute.Categories.toKey() },
                        onOpenTrash = { routeKey = VaultRoute.Trash.toKey() },
                        onOpenGenerator = { routeKey = VaultRoute.Generator.toKey() },
                        onOpenAuthenticator = { routeKey = VaultRoute.Authenticator.toKey() },
                        onOpenSecurity = { routeKey = VaultRoute.Security.toKey() },
                        onOpenBackup = { routeKey = VaultRoute.Backup.toKey() }
                    )

                    TabRoute.SETTINGS -> SettingsScreen(
                        settings = settings,
                        onThemeChange = onThemeChange,
                        onLanguageChange = onLanguageChange,
                        onAutofillEnabledChange = onAutofillEnabledChange,
                        onLockAfterAutofillChange = onLockAfterAutofillChange,
                        onUpdateCheckEnabledChange = onUpdateCheckEnabledChange,
                        onBlockScreenshotsChange = onBlockScreenshotsChange,
                        onLockNow = onLockNow
                    )
                }
            }
        }

        // نوار پایین فقط در تب‌های ریشه (صفحه‌ی تودرتو نوار خودش را دارد)
        if (route == null) {
            VultaBottomBar(
                tabs = tabs,
                current = tab,
                onSelect = { tab = it },
                modifier = Modifier.navigationBarsPadding()
            )
        } else {
            Box(modifier = Modifier.navigationBarsPadding())
        }
    }
}

private const val SPLASH_DURATION_MS = 900L
