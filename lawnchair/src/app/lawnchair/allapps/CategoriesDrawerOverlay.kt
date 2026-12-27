package app.lawnchair.allapps

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush as BrushIcon
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsMartialArts
import androidx.compose.material.icons.filled.SportsMotorsports
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.android.launcher3.R
import com.android.launcher3.model.data.AppInfo
import androidx.compose.ui.res.stringResource
import app.lawnchair.util.categorizeAppsWithSystemAndGoogle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Full-screen category browser shown in place of the normal All Apps grid. */
object CategoriesDrawerOverlay {
    class State(apps: List<AppInfo>, categorySource: String) {
        var apps by mutableStateOf(apps)
        var categorySource by mutableStateOf(categorySource)
        var categorySelected = false
        var backHandler: (() -> Boolean)? = null
    }

    @JvmStatic
    fun create(context: Context, apps: List<AppInfo>, categorySource: String): ComposeView {
        val state = State(apps, categorySource)
        return ComposeView(context).apply {
            setTag(state)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { CategoriesDrawerContent(context, state) }
        }
    }

    @JvmStatic
    fun update(view: ComposeView, apps: List<AppInfo>, categorySource: String) {
        val state = view.tag as? State ?: return
        state.apps = apps
        state.categorySource = categorySource
    }

    @JvmStatic
    fun canHandleBack(view: ComposeView?): Boolean =
        (view?.tag as? State)?.categorySelected == true

    @JvmStatic
    fun handleBack(view: ComposeView?): Boolean =
        (view?.tag as? State)?.backHandler?.invoke() == true
}

private data class DrawerCategory(
    val id: String,
    val title: String,
    val key: String,
    val packages: Set<String>,
)
private data class DrawerApp(val packageName: String, val title: String, val app: AppInfo?)
private data class DrawerUsage(val lastUsedTime: Long, val foregroundTime: Long)
private enum class DrawerPage(val label: String) { CATEGORIES("Categories"), FAVORITES("Favorites"), MOST_USED("Most used"), RECENT("Recent"), ALL("All apps") }
private enum class CategorySourceIssue(val messageRes: Int) {
    APP_LAUNCHER_MISSING(R.string.drawer_categories_applauncher_missing),
    ACCESS_DISABLED(R.string.drawer_categories_applauncher_access_disabled),
    PROVIDER_UNAVAILABLE(R.string.drawer_categories_applauncher_unavailable),
    NO_CATEGORIES(R.string.drawer_categories_applauncher_no_categories),
    NO_MATCHING_APPS(R.string.drawer_categories_applauncher_no_apps),
}
private data class SharedCategoryRead(
    val categories: List<DrawerCategory>,
    val issue: CategorySourceIssue? = null,
)

private const val APP_LAUNCHER_FORK_URL = "https://github.com/nascentt/applauncher"

private fun openAppLauncherFork(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(APP_LAUNCHER_FORK_URL))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoriesDrawerContent(
    context: Context,
    state: CategoriesDrawerOverlay.State,
) {
    val apps = state.apps
    val categorySource = state.categorySource
    val prefs = remember { context.getSharedPreferences("nightly_categories_drawer", Context.MODE_PRIVATE) }
    var categories by remember { mutableStateOf<List<DrawerCategory>>(emptyList()) }
    var categorySourceIssue by remember { mutableStateOf<CategorySourceIssue?>(null) }
    var selectedCategory by remember { mutableStateOf<DrawerCategory?>(null) }
    var page by remember { mutableStateOf(DrawerPage.CATEGORIES) }
    var query by remember { mutableStateOf("") }
    SideEffect {
        state.categorySelected = selectedCategory != null
        state.backHandler = {
            if (selectedCategory != null) {
                selectedCategory = null
                query = ""
                true
            } else false
        }
    }
    var showGames by remember { mutableStateOf(false) }
    var categoryRefresh by remember { mutableStateOf(0) }
    var showOptions by remember { mutableStateOf(false) }
    var showHiddenApps by remember(page) {
        mutableStateOf(prefs.getBoolean("show_hidden_${page.name.lowercase()}", false))
    }
    var hiddenPackages by remember(page) {
        mutableStateOf(prefs.getStringSet("hidden_${page.name.lowercase()}", emptySet()).orEmpty().toSet())
    }
    var appForActions by remember { mutableStateOf<DrawerApp?>(null) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet()).orEmpty().toSet()) }
    var usageAccessGranted by remember { mutableStateOf(false) }
    var usageByPackage by remember { mutableStateOf<Map<String, DrawerUsage>>(emptyMap()) }
    var usageRefresh by remember { mutableStateOf(0) }
    val drawerApps = remember(apps) { apps.mapNotNull { app ->
        val pkg = app.targetPackage ?: return@mapNotNull null
        DrawerApp(pkg, app.title?.toString().orEmpty(), app)
    }.distinctBy { it.packageName }.sortedBy { it.title.lowercase() } }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                usageRefresh++
                categoryRefresh++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(apps, page, usageRefresh) {
        usageAccessGranted = withContext(Dispatchers.IO) {
            val appOps = context.getSystemService(AppOpsManager::class.java)
            appOps?.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            ) == AppOpsManager.MODE_ALLOWED
        }
        if (usageAccessGranted) {
            val service = context.getSystemService(UsageStatsManager::class.java)
            val now = System.currentTimeMillis()
            usageByPackage = withContext(Dispatchers.IO) {
                service?.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY,
                    now - 30L * 24 * 60 * 60 * 1000,
                    now,
                ).orEmpty().groupBy { it.packageName }
                    .mapValues { (_, entries) ->
                        DrawerUsage(
                            lastUsedTime = entries.maxOfOrNull { it.lastTimeUsed } ?: 0L,
                            foregroundTime = entries.sumOf { it.totalTimeInForeground.toLong() },
                        )
                    }
            }.orEmpty()
        } else {
            usageByPackage = emptyMap()
        }
    }

    LaunchedEffect(apps, categorySource, categoryRefresh) {
        if (categorySource == "applauncher") {
            val result = withContext(Dispatchers.IO) { readSharedCategories(context, drawerApps) }
            categories = result.categories
            categorySourceIssue = result.issue
        } else {
            categories = withContext(Dispatchers.IO) {
                categorizeAppsWithSystemAndGoogle(apps, context).map { (name, members) ->
                    DrawerCategory(name, name, categoryKey(name), members.mapNotNull { it.targetPackage }.toSet())
                }
            }
            categorySourceIssue = null
        }
    }

    val visibleApps = when {
        selectedCategory != null -> drawerApps.filter { it.packageName in selectedCategory!!.packages }
        page == DrawerPage.FAVORITES -> drawerApps.filter { it.packageName in favorites }
        page == DrawerPage.MOST_USED -> drawerApps
            .filter { (usageByPackage[it.packageName]?.foregroundTime ?: 0L) > 0L }
            .sortedByDescending { usageByPackage[it.packageName]?.foregroundTime ?: 0L }
        page == DrawerPage.RECENT -> drawerApps
            .filter { (usageByPackage[it.packageName]?.lastUsedTime ?: 0L) > 0L }
            .sortedByDescending { usageByPackage[it.packageName]?.lastUsedTime ?: 0L }
            .take(30)
        else -> drawerApps
    }.filter { it.title.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true) }
        .filter { showHiddenApps || it.packageName !in hiddenPackages }

    appForActions?.let { app ->
        AlertDialog(
            onDismissRequest = { appForActions = null },
            title = { Text(app.title) },
            text = { Text(stringResource(R.string.drawer_categories_long_press_hint)) },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            hiddenPackages = if (app.packageName in hiddenPackages) hiddenPackages - app.packageName else hiddenPackages + app.packageName
                            prefs.edit().putStringSet("hidden_${page.name.lowercase()}", hiddenPackages).apply()
                            appForActions = null
                        },
                    ) {
                        Text(stringResource(if (app.packageName in hiddenPackages) R.string.drawer_categories_unhide else R.string.drawer_categories_hide))
                    }
                    androidx.compose.material3.TextButton(
                        onClick = {
                            favorites = if (app.packageName in favorites) favorites - app.packageName else favorites + app.packageName
                            prefs.edit().putStringSet("favorites", favorites).apply()
                            appForActions = null
                        },
                    ) {
                        Text(stringResource(if (app.packageName in favorites) R.string.drawer_categories_remove_favorite else R.string.drawer_categories_add_favorite))
                    }
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { appForActions = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    Surface(
        Modifier.fillMaxSize().pointerInput(selectedCategory, page, showGames) {
            if (selectedCategory == null) {
                val swipeThreshold = 32.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    var totalX = 0f
                    var totalY = 0f
                    var switched = false
                    var pointerDown = true
                    while (pointerDown) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val delta = change.position - change.previousPosition
                        totalX += delta.x
                        totalY += delta.y
                        pointerDown = change.pressed
                        if (!switched && kotlin.math.abs(totalX) >= swipeThreshold &&
                            kotlin.math.abs(totalX) > kotlin.math.abs(totalY) * 1.2f
                        ) {
                            if (page == DrawerPage.CATEGORIES) {
                                if (showGames) {
                                    if (totalX > 0f) {
                                        showGames = false
                                    } else {
                                        page = DrawerPage.FAVORITES
                                        query = ""
                                    }
                                } else {
                                    showGames = totalX < 0f
                                }
                            } else {
                                val nextIndex = (page.ordinal + if (totalX < 0f) 1 else -1)
                                    .coerceIn(DrawerPage.CATEGORIES.ordinal, DrawerPage.ALL.ordinal)
                                if (nextIndex != page.ordinal) {
                                    page = DrawerPage.entries[nextIndex]
                                    query = ""
                                    hiddenPackages = prefs.getStringSet(
                                        "hidden_${page.name.lowercase()}", emptySet(),
                                    ).orEmpty().toSet()
                                }
                            }
                            switched = true
                        }
                        if (switched) change.consume()
                        if (!switched && kotlin.math.abs(totalY) >= swipeThreshold &&
                            kotlin.math.abs(totalY) > kotlin.math.abs(totalX) * 1.2f
                        ) return@awaitEachGesture
                    }
                }
            }
        },
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (selectedCategory != null) {
                    androidx.compose.material3.TextButton(onClick = { selectedCategory = null; query = "" }) {
                        Text("Back")
                    }
                }
                Text(
                    selectedCategory?.title ?: page.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (selectedCategory == null && page == DrawerPage.CATEGORIES) {
                    androidx.compose.material3.TextButton(onClick = { categoryRefresh++ }) {
                        Text(stringResource(R.string.drawer_categories_refresh))
                    }
                }
                Box {
                    IconButton(onClick = { showOptions = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.drawer_categories_options))
                    }
                    DropdownMenu(expanded = showOptions, onDismissRequest = { showOptions = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(if (showHiddenApps) R.string.drawer_categories_hide_hidden else R.string.drawer_categories_show_hidden)) },
                            onClick = {
                                showHiddenApps = !showHiddenApps
                                prefs.edit().putBoolean("show_hidden_${page.name.lowercase()}", showHiddenApps).apply()
                                showOptions = false
                            },
                        )
                    }
                }
            }
            if (selectedCategory == null) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DrawerPage.entries.forEach { tab ->
                        FilterChip(selected = page == tab, onClick = { page = tab; query = "" }, label = { Text(tab.label) })
                    }
                }
            }
            if (selectedCategory == null && page == DrawerPage.CATEGORIES) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(selected = !showGames, onClick = { showGames = false }, label = { Text(stringResource(R.string.drawer_categories_apps_filter)) })
                    FilterChip(selected = showGames, onClick = { showGames = true }, label = { Text(stringResource(R.string.drawer_categories_games_filter)) })
                }
            }
            if (selectedCategory != null || page != DrawerPage.CATEGORIES) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    singleLine = true,
                    label = { Text(stringResource(R.string.drawer_categories_search)) },
                )
            }
            if (selectedCategory == null && page in setOf(DrawerPage.MOST_USED, DrawerPage.RECENT) && !usageAccessGranted) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(stringResource(R.string.drawer_categories_usage_access_required))
                    androidx.compose.material3.TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                    ) {
                        Text(stringResource(R.string.drawer_categories_grant_usage_access))
                    }
                }
            } else if (selectedCategory == null && page in setOf(DrawerPage.MOST_USED, DrawerPage.RECENT) && visibleApps.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(if (page == DrawerPage.MOST_USED) {
                        R.string.drawer_categories_most_used_empty
                    } else {
                        R.string.drawer_categories_recent_empty
                    }))
                }
            } else if (selectedCategory == null && page == DrawerPage.CATEGORIES && categorySourceIssue != null) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        stringResource(categorySourceIssue!!.messageRes),
                        textAlign = TextAlign.Center,
                    )
                    if (categorySourceIssue == CategorySourceIssue.APP_LAUNCHER_MISSING ||
                        categorySourceIssue == CategorySourceIssue.PROVIDER_UNAVAILABLE
                    ) {
                        androidx.compose.material3.TextButton(
                            onClick = { openAppLauncherFork(context) },
                        ) {
                            Text(stringResource(R.string.drawer_categories_get_applauncher_fork))
                        }
                    }
                    if (categorySourceIssue != CategorySourceIssue.APP_LAUNCHER_MISSING) {
                        androidx.compose.material3.TextButton(
                            onClick = {
                                context.packageManager.getLaunchIntentForPackage("com.altlimit.applauncher")?.let { launchIntent ->
                                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(launchIntent)
                                }
                            },
                        ) {
                            Text(stringResource(R.string.drawer_categories_open_applauncher))
                        }
                    }
                    androidx.compose.material3.TextButton(onClick = { categoryRefresh++ }) {
                        Text(stringResource(R.string.drawer_categories_retry_source))
                    }
                }
            } else if (selectedCategory == null && page == DrawerPage.CATEGORIES) {
                if (showGames && categorySource != "applauncher") {
                    val gamePackages = categories.filter { it.key.contains("GAME", ignoreCase = true) }
                        .flatMap { it.packages }.toSet()
                    val gameApps = visibleApps.filter { it.packageName in gamePackages }
                    if (gameApps.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.drawer_categories_no_games))
                        }
                    } else {
                        DrawerAppsGrid(context, gameApps, favorites) { appForActions = it }
                    }
                } else {
                    val categoryItems = categories.filter { it.key.contains("GAME", ignoreCase = true) == showGames }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 176.dp),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(categoryItems, key = { it.id }) { category ->
                            DrawerCategoryCard(category) { selectedCategory = category }
                        }
                    }
                }
            } else {
                DrawerAppsGrid(context, visibleApps, favorites) { appForActions = it }
            }
        }
    }
}

private fun categoryKey(name: String) = name.trim().uppercase().replace(Regex("[^A-Z0-9]+"), "_").trim('_')

@Composable
private fun DrawerAppsGrid(
    context: Context,
    apps: List<DrawerApp>,
    favorites: Set<String>,
    onLongClick: (DrawerApp) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 128.dp),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(apps, key = { it.packageName }) { item ->
            DrawerAppCard(
                context = context,
                app = item,
                favorite = item.packageName in favorites,
                onClick = {
                    val launchIntent = context.packageManager.getLaunchIntentForPackage(item.packageName)
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launchIntent)
                    }
                },
                onLongClick = { onLongClick(item) },
            )
        }
    }
}

@Composable
private fun DrawerCategoryCard(category: DrawerCategory, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().height(112.dp)) {
        Row(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CategoryIcon(category.key)
            Column(verticalArrangement = Arrangement.Center) {
                Text(category.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${category.packages.size} apps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CategoryIcon(key: String) {
    val palettes = listOf(
        listOf(Color(0xFFE94D56), Color(0xFF9C394F)),
        listOf(Color(0xFF36A786), Color(0xFF3676BA)),
        listOf(Color(0xFF8C4FE0), Color(0xFFDB4A9E)),
        listOf(Color(0xFF367BCB), Color(0xFF36B3C1)),
        listOf(Color(0xFF278D67), Color(0xFF56B982)),
        listOf(Color(0xFFE3483D), Color(0xFF733C9F)),
    )
    val colors = palettes[(key.hashCode() and Int.MAX_VALUE) % palettes.size]
    val icon = when (key.uppercase()) {
        "ART_AND_DESIGN", "PERSONALIZATION" -> Icons.Filled.BrushIcon
        "BOOKS_AND_REFERENCE" -> Icons.Filled.MenuBook
        "BUSINESS" -> Icons.Filled.Work
        "COMICS", "COMMUNICATION" -> Icons.Filled.ChatBubble
        "EDUCATION", "GAME_EDUCATIONAL" -> Icons.Filled.School
        "ENTERTAINMENT" -> Icons.Filled.Movie
        "EVENTS" -> Icons.Filled.CalendarMonth
        "FINANCE" -> Icons.Filled.CreditCard
        "FOOD_AND_DRINK", "SHOPPING" -> Icons.Filled.ShoppingCart
        "HEALTH_AND_FITNESS", "MEDICAL" -> Icons.Filled.Favorite
        "HOUSE_AND_HOME" -> Icons.Filled.Home
        "LIBRARIES_AND_DEMO" -> Icons.Filled.Science
        "LIFESTYLE", "SOCIAL" -> Icons.Filled.People
        "MAPS_AND_NAVIGATION" -> Icons.Filled.Category
        "MUSIC_AND_AUDIO" -> Icons.Filled.MusicNote
        "NEWS_AND_MAGAZINES" -> Icons.Filled.Newspaper
        "PHOTOGRAPHY" -> Icons.Filled.CameraAlt
        "PRODUCTIVITY" -> Icons.Filled.CheckBox
        "SPORTS" -> Icons.Filled.SportsSoccer
        "GAME_SPORTS" -> Icons.Filled.SportsFootball
        "TOOLS" -> Icons.Filled.Build
        "TRAVEL_AND_LOCAL" -> Icons.Filled.Flight
        "VIDEO_PLAYERS" -> Icons.Filled.PlayCircle
        "WEATHER" -> Icons.Filled.Cloud
        "GAME_ACTION" -> Icons.Filled.SportsMartialArts
        "GAME_ADVENTURE" -> Icons.Filled.Explore
        "GAME_ARCADE", "--GAMES--" -> Icons.Filled.SportsEsports
        "GAME_BOARD" -> Icons.Filled.GridOn
        "GAME_CARD" -> Icons.Filled.Style
        "GAME_CASINO" -> Icons.Filled.Category
        "GAME_CASUAL" -> Icons.Filled.Category
        "GAME_PUZZLE" -> Icons.Filled.Extension
        "GAME_RACING" -> Icons.Filled.SportsMotorsports
        "GAME_ROLE_PLAYING" -> Icons.Filled.Shield
        "GAME_SIMULATION" -> Icons.Filled.PrecisionManufacturing
        "GAME_STRATEGY" -> Icons.Filled.Psychology
        "GAME_TRIVIA" -> Icons.Filled.Quiz
        "GAME_WORD" -> Icons.Filled.TextFields
        else -> Icons.Filled.Category
    }
    androidx.compose.foundation.layout.Box(
        modifier = Modifier.size(44.dp).background(Brush.linearGradient(colors), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerAppCard(
    context: Context,
    app: DrawerApp,
    favorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val icon = remember(app.packageName) {
        runCatching { context.packageManager.getApplicationIcon(app.packageName) }.getOrNull()
    }
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) {
                Image(rememberDrawablePainter(drawable = icon), contentDescription = app.title, modifier = Modifier.size(48.dp))
            } else {
                Icon(Icons.Filled.Category, contentDescription = null, modifier = Modifier.size(48.dp))
            }
            Text(
                text = (if (favorite) "★ " else "") + app.title,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun Long?.orZero() = this ?: 0L

private fun readSharedCategories(context: Context, apps: List<DrawerApp>): SharedCategoryRead {
    val provider = "com.altlimit.applauncher.categorybridge"
    try {
        context.packageManager.getApplicationInfo("com.altlimit.applauncher", 0)
        val cursor = context.contentResolver.query(
            Uri.parse("content://$provider/categories"), null, null, null, null,
        ) ?: return SharedCategoryRead(emptyList(), CategorySourceIssue.PROVIDER_UNAVAILABLE)
        var foundNamedCategory = false
        val installedPackages = apps.map { it.packageName }.toSet()
        val loaded = cursor.use { rows ->
            val idCol = rows.getColumnIndexOrThrow("_id")
            val nameCol = rows.getColumnIndexOrThrow("name")
            val keyCol = rows.getColumnIndex("key")
            buildList {
                while (rows.moveToNext()) {
                    val id = rows.getLong(idCol)
                    val name = rows.getString(nameCol)?.trim().orEmpty()
                    if (name.isEmpty()) continue
                    val key = if (keyCol >= 0) rows.getString(keyCol).orEmpty() else categoryKey(name)
                    if (key.startsWith("--")) continue
                    foundNamedCategory = true
                    val appCursor = context.contentResolver.query(
                        Uri.parse("content://$provider/apps/$id"), null, null, null, null,
                    ) ?: continue
                    val packages = appCursor.use { members ->
                        val packageCol = members.getColumnIndex("package")
                        if (packageCol < 0) emptySet()
                        else buildSet {
                            while (members.moveToNext()) members.getString(packageCol)?.let(::add)
                        }
                    }.intersect(installedPackages)
                    if (packages.isNotEmpty()) add(DrawerCategory("$id", name, key, packages))
                }
            }
        }
        val issue = when {
            loaded.isNotEmpty() -> null
            foundNamedCategory -> CategorySourceIssue.NO_MATCHING_APPS
            else -> CategorySourceIssue.NO_CATEGORIES
        }
        return SharedCategoryRead(loaded, issue)
    } catch (_: PackageManager.NameNotFoundException) {
        return SharedCategoryRead(emptyList(), CategorySourceIssue.APP_LAUNCHER_MISSING)
    } catch (_: SecurityException) {
        return SharedCategoryRead(emptyList(), CategorySourceIssue.ACCESS_DISABLED)
    } catch (_: Exception) {
        return SharedCategoryRead(emptyList(), CategorySourceIssue.PROVIDER_UNAVAILABLE)
    }
}
