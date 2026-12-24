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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.components.IosTabBar
import de.girocrab.wallet.ui.components.LocalIosStyle
import de.girocrab.wallet.ui.components.TabItem
import de.girocrab.wallet.ui.components.TopAppBar
import de.girocrab.wallet.ui.screens.BudgetDetailContent
import de.girocrab.wallet.ui.screens.HomeScreen
import de.girocrab.wallet.ui.screens.PlanningScreen
import de.girocrab.wallet.ui.screens.StatsScreen
import de.girocrab.wallet.ui.screens.WalletBottomPeriodBar
import de.girocrab.wallet.ui.theme.GiroWalletTheme
import de.girocrab.wallet.ui.theme.WalletEmerald
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
class StoreScreenshotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private data class ScreenshotSpec(
        val slug: String,
        val style: PosterStyle,
        val headline: String,
        val subtitle: String,
        val statusBarColor: Color = Color(0xFFF3F6F9),
        val content: @Composable () -> Unit,
    )

    @Test
    fun googlePlay() = generate(PosterFormat.ANDROID, listOf("en-US", "de-DE")) { fastlane("metadata/android/$it/images/phoneScreenshots") }

    @Test
    @Config(sdk = [34], qualifiers = "w430dp-h932dp-xxhdpi")
    fun appStore() = generate(PosterFormat.IPHONE, listOf("en-US", "de-DE")) { fastlane("screenshots/ios/$it") }

    private fun generate(format: PosterFormat, languages: List<String>, folder: (String) -> File) {
        assumeTrue(
            "Skipping store screenshot generation unless -Dcashfolio.screenshots=true is set",
            java.lang.Boolean.getBoolean("cashfolio.screenshots"),
        )
        for (language in languages) {
            Locale.setDefault(Locale.forLanguageTag(language))
            render(format, language, folder(language).apply { mkdirs() })
        }
    }

    private var activeFrame by mutableStateOf<ScreenshotFrame?>(null)
    private var contentSet = false

    private class ScreenshotFrame(val key: String, val format: PosterFormat, val spec: ScreenshotSpec)

    private fun render(format: PosterFormat, language: String, outDir: File) {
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
                headline = tr("All accounts.\nOne clear view.", "Alle Konten.\nEin klarer Blick."),
                subtitle = tr("Bank accounts, savings, ETFs and cash,\nencrypted on your phone.", "Girokonto, Tagesgeld, ETFs und Bargeld,\nverschlüsselt auf deinem Handy."),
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
                headline = tr("See where your\nmoney goes", "Sieh, wohin dein\nGeld geht"),
                subtitle = tr("Spending, income and net worth\nat a glance.", "Ausgaben, Einnahmen und Vermögen\nauf einen Blick."),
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
                headline = tr("Will your budget\nlast the month?", "Reicht dein Budget\nbis zum Monatsende?"),
                subtitle = tr("See what is left\nand what you can spend per day.", "Sieh, was übrig ist\nund was du pro Tag ausgeben kannst."),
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
                headline = tr("Budgets and bills\nunder control", "Budgets und Zahlungen\nim Griff"),
                subtitle = tr("Set limits and see\nwhich payments are coming up.", "Setz dir Limits und sieh,\nwas demnächst abgeht."),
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
                headline = tr("Your ETFs and stocks\nat a glance", "Deine ETFs und Aktien\nim Blick"),
                subtitle = tr("Value, gains and losses\nof your investments in euros.", "Wert, Gewinn und Verlust\ndeiner Anlagen in Euro."),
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

        if (!contentSet) {
            contentSet = true
            composeRule.setContent {
                val frame = activeFrame ?: return@setContent
                key(frame.key) {
                    CompositionLocalProvider(LocalIosStyle provides (frame.format == PosterFormat.IPHONE)) {
                        GiroWalletTheme(darkTheme = false) {
                            StorePoster(
                                headline = frame.spec.headline,
                                subtitle = frame.spec.subtitle,
                                style = frame.spec.style,
                                format = frame.format,
                                statusBarColor = frame.spec.statusBarColor,
                                screen = frame.spec.content,
                            )
                        }
                    }
                }
            }
        }

        for (spec in specs) {
            composeRule.runOnIdle { activeFrame = ScreenshotFrame("$language-${spec.slug}", format, spec) }
            composeRule.waitForIdle()
            val bitmap = captureComposeBitmap(format.width * 3, format.height * 3)
            // Without transparency, which the App Store does not accept
            bitmap.setHasAlpha(false)
            FileOutputStream(File(outDir, "${spec.slug}.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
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

    /** Tests run in android/app, the store files are at the top of the project. */
    private fun fastlane(path: String) = File("../../fastlane/$path")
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
                            WalletTab.RECORDS -> tr("Records", "Buchungen")
                            WalletTab.PLANNING -> tr("Planning", "Planung")
                            WalletTab.STATS -> tr("Statistics", "Statistik")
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
                val tabs = WalletTab.entries.map { tab ->
                    val icon = when (tab) {
                        WalletTab.HOME -> Icons.Rounded.Home
                        WalletTab.RECORDS -> Icons.Rounded.ReceiptLong
                        WalletTab.PLANNING -> Icons.Rounded.CalendarMonth
                        WalletTab.STATS -> Icons.Rounded.BarChart
                    }
                    TabItem(tab.label, icon, state.selectedTab == tab) {}
                }
                if (LocalIosStyle.current) {
                    IosTabBar(tabs)
                } else {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        for (tab in tabs) {
                            NavigationBarItem(
                                selected = tab.selected,
                                onClick = {},
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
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
