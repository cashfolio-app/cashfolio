package de.girocrab.wallet.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.model.StatsTab
import de.girocrab.wallet.model.WalletTab
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.ui.screens.BudgetDetailContent
import de.girocrab.wallet.ui.screens.HomeScreen
import de.girocrab.wallet.ui.screens.PlanningScreen
import de.girocrab.wallet.ui.screens.StatsScreen
import de.girocrab.wallet.ui.screens.WalletBottomPeriodBar
import de.girocrab.wallet.ui.theme.GiroWalletTheme
import de.girocrab.wallet.ui.theme.WalletEmerald
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
class StoreScreenshotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private data class ScreenshotSpec(
        val slug: String,
        val style: PosterStyle,
        val headlineEn: String,
        val subtitleEn: String,
        val headlineDe: String,
        val subtitleDe: String,
        val statusBarColor: Color = Color(0xFFF3F6F9),
        val content: @Composable () -> Unit,
    )

    @Test
    fun generateStoreScreenshots() {
        assumeTrue(
            "Skipping store screenshot generation unless -Dcashfolio.screenshots=true is set",
            java.lang.Boolean.getBoolean("cashfolio.screenshots"),
        )

        val homeState = StoreScreenshotFixtures.buildBaseState(selectedTab = WalletTab.HOME)
        val statsState = StoreScreenshotFixtures.buildBaseState(
            selectedTab = WalletTab.STATS,
            selectedStatsTab = StatsTab.SPENDING,
        )
        val planningState = StoreScreenshotFixtures.buildBaseState(selectedTab = WalletTab.PLANNING)
        val portfolioState = StoreScreenshotFixtures.buildBaseState(
            selectedTab = WalletTab.HOME,
            selectedAccountIds = setOf(StoreScreenshotFixtures.ACCOUNT_ETF_ID),
        )
        val groceriesBudget = planningState.walletBudgets.first()
        val groceriesSnapshot = StoreScreenshotFixtures.buildGroceriesBudgetSnapshot(planningState)

        val specs = listOf(
            ScreenshotSpec(
                slug = "1-Dashboard",
                style = PosterStyle.Brand,
                headlineEn = "All accounts.\nOne clear view.",
                subtitleEn = "Checking, savings, ETFs & cash — 100% encrypted on your device.",
                headlineDe = "Alle Konten.\nEin klarer Blick.",
                subtitleDe = "Giro, Tagesgeld, ETFs & Bargeld — 100 % lokal verschlüsselt.",
                content = {
                    MockWalletAppShell(state = homeState) {
                        HomeScreen(
                            state = homeState,
                            onSelectSingleAccount = {},
                            onToggleAccount = {},
                            onClearAccounts = {},
                            onAddAccountClick = {},
                            onOpenRecords = {},
                            onOpenPlanning = {},
                            onOpenBudgetDetail = {},
                            onOpenStatsTab = {},
                            onBookingClick = {},
                            onCategoryIconClick = {},
                            onEditAccountClick = {},
                            onManageAccountsClick = {},
                            onRefreshPrices = {},
                            onOpenPortfolio = {},
                        )
                    }
                },
            ),
            ScreenshotSpec(
                slug = "2-Statistics",
                style = PosterStyle.Brand,
                headlineEn = "See where your\nmoney goes",
                subtitleEn = "Spending, income and net worth in three clear views.",
                headlineDe = "Sieh, wohin dein\nGeld geht",
                subtitleDe = "Ausgaben, Einnahmen und Vermögen in drei klaren Ansichten.",
                content = {
                    MockWalletAppShell(state = statsState) {
                        StatsScreen(
                            state = statsState,
                            onSelectStatsTab = {},
                        )
                    }
                },
            ),
            ScreenshotSpec(
                slug = "3-BudgetAnalysis",
                style = PosterStyle.Paper,
                headlineEn = "Smart budget\nforecasting",
                subtitleEn = "See your daily pace, month-end projection and category split.",
                headlineDe = "Smarte Budget-\nPrognosen",
                subtitleDe = "Tagesdurchschnitt, Monatsprognose und Kategorien auf einen Blick.",
                statusBarColor = Color.White,
                content = {
                    BudgetDetailContent(
                        budget = groceriesBudget,
                        state = planningState,
                        refreshKey = "store-screenshot",
                        onLoadAnalysis = { _, _ -> groceriesSnapshot },
                        onEditBudget = {},
                        onBookingClick = {},
                        onCategoryIconClick = {},
                        onDismiss = {},
                        initialSnapshot = groceriesSnapshot,
                    )
                },
            ),
            ScreenshotSpec(
                slug = "4-Planning",
                style = PosterStyle.Paper,
                headlineEn = "Stay ahead of\nmonthly bills",
                subtitleEn = "Category budgets, standing orders and recurring payments in sync.",
                headlineDe = "Budgets & Fixkosten\nim Griff",
                subtitleDe = "Monatsbudgets, Daueraufträge und wiederkehrende Zahlungen.",
                content = {
                    MockWalletAppShell(state = planningState) {
                        PlanningScreen(
                            state = planningState,
                            onAddOrEditBudget = {},
                            onOpenBudgetDetail = {},
                        )
                    }
                },
            ),
            ScreenshotSpec(
                slug = "5-Portfolio",
                style = PosterStyle.Brand,
                headlineEn = "Live ETF &\nportfolio tracking",
                subtitleEn = "Monitor your holdings, average buy price and real-time gains.",
                headlineDe = "ETFs & Depot\nlive verfolgen",
                subtitleDe = "Positionen, Einstandskurs und Performance direkt im Überblick.",
                content = {
                    MockWalletAppShell(state = portfolioState, showFab = false) {
                        HomeScreen(
                            state = portfolioState,
                            onSelectSingleAccount = {},
                            onToggleAccount = {},
                            onClearAccounts = {},
                            onAddAccountClick = {},
                            onOpenRecords = {},
                            onOpenPlanning = {},
                            onOpenBudgetDetail = {},
                            onOpenStatsTab = {},
                            onBookingClick = {},
                            onCategoryIconClick = {},
                            onEditAccountClick = {},
                            onManageAccountsClick = {},
                            onRefreshPrices = {},
                            onOpenPortfolio = {},
                        )
                    }
                },
            ),
        )

        val fastlaneRoot = resolveFastlaneAndroidDir()
        val locales = listOf(
            "en-US" to Locale.US,
            "de-DE" to Locale.GERMANY,
        )

        data class RenderFrame(
            val key: String,
            val headline: String,
            val subtitle: String,
            val style: PosterStyle,
            val statusBarColor: Color,
            val content: @Composable () -> Unit,
        )

        var activeFrame by mutableStateOf<RenderFrame?>(null)
        composeRule.setContent {
            val frame = activeFrame ?: return@setContent
            key(frame.key) {
                GiroWalletTheme(darkTheme = false) {
                    StorePoster(
                        headline = frame.headline,
                        subtitle = frame.subtitle,
                        style = frame.style,
                        statusBarColor = frame.statusBarColor,
                        screen = frame.content,
                    )
                }
            }
        }

        for ((localeDir, locale) in locales) {
            Locale.setDefault(locale)
            val outDir = File(fastlaneRoot, "$localeDir/images/phoneScreenshots").apply { mkdirs() }
            for (spec in specs) {
                val isGerman = localeDir.startsWith("de")
                val outFile = File(outDir, "${spec.slug}.png")
                activeFrame = RenderFrame(
                    key = "$localeDir-${spec.slug}",
                    headline = if (isGerman) spec.headlineDe else spec.headlineEn,
                    subtitle = if (isGerman) spec.subtitleDe else spec.subtitleEn,
                    style = spec.style,
                    statusBarColor = spec.statusBarColor,
                    content = spec.content,
                )
                composeRule.waitForIdle()

                val bitmap = captureComposeBitmap(1080, 1920)
                assertEquals("Expected 1080px width for ${outFile.name}", 1080, bitmap.width)
                assertEquals("Expected 1920px height for ${outFile.name}", 1920, bitmap.height)

                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
            }
        }
    }

    private fun captureComposeBitmap(widthPx: Int, heightPx: Int): Bitmap {
        var result: Bitmap? = null
        composeRule.runOnIdle {
            val contentRoot = composeRule.activity.findViewById<ViewGroup>(android.R.id.content)
            val targetView = contentRoot.getChildAt(0) ?: contentRoot
            if (targetView.width != widthPx || targetView.height != heightPx) {
                targetView.measure(
                    View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
                )
                targetView.layout(0, 0, widthPx, heightPx)
            }
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bitmap)
            targetView.draw(canvas)
            result = bitmap
        }
        return requireNotNull(result) { "Failed to capture bitmap from ComposeView" }
    }

    private fun resolveFastlaneAndroidDir(): File {
        val candidates = listOf(
            File("../../fastlane/metadata/android"),
            File("../fastlane/metadata/android"),
            File("fastlane/metadata/android"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: File("../../fastlane/metadata/android").also { it.mkdirs() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MockWalletAppShell(
    state: WalletUiState,
    showFab: Boolean = true,
    content: @Composable () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Text(
                        text = when (state.selectedTab) {
                            WalletTab.HOME -> "CashFolio"
                            WalletTab.RECORDS -> "Records"
                            WalletTab.PLANNING -> "Planning"
                            WalletTab.STATS -> "Statistics"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    if (state.selectedTab == WalletTab.HOME || state.selectedTab == WalletTab.RECORDS) {
                        IconButton(onClick = {}) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Bank Sync",
                                tint = WalletEmerald,
                            )
                        }
                    }
                    IconButton(onClick = {}) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = "Privacy",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = {}) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (showFab) {
                FloatingActionButton(
                    onClick = {},
                    containerColor = WalletEmerald,
                    contentColor = Color.White,
                    shape = CircleShape,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Record", modifier = Modifier.size(28.dp))
                }
            }
        },
        bottomBar = {
            Column {
                if (state.selectedTab == WalletTab.RECORDS || state.selectedTab == WalletTab.STATS) {
                    WalletBottomPeriodBar(
                        state = state,
                        showDirectionAndCategory = state.selectedTab == WalletTab.RECORDS,
                        onSelectRange = {},
                        onStepPeriod = {},
                        onSetCustomRange = { _, _ -> },
                        onOpenSheet = {},
                    )
                }
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    WalletTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            WalletTab.HOME -> Icons.Rounded.Home
                            WalletTab.RECORDS -> Icons.Rounded.ReceiptLong
                            WalletTab.PLANNING -> Icons.Rounded.CalendarMonth
                            WalletTab.STATS -> Icons.Rounded.BarChart
                        }
                        NavigationBarItem(
                            selected = state.selectedTab == tab,
                            onClick = {},
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            content()
        }
    }
}
