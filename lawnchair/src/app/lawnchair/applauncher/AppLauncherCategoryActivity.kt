/*
 * Copyright 2026, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair.applauncher

import android.content.Intent
import android.content.Context
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Casino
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
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.theme.EdgeToEdge
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.R
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CATEGORY_PROVIDER_AUTHORITY = "com.altlimit.applauncher.categorybridge"
private const val APPLAUNCHER_PACKAGE = "com.altlimit.applauncher"
private const val APPLAUNCHER_REPOSITORY_URL = "https://github.com/nascentt/applauncher"
private val CATEGORIES_URI = Uri.parse("content://$CATEGORY_PROVIDER_AUTHORITY/categories")

private data class AppCategory(
    val id: Long,
    val name: String,
    val key: String,
    val appCount: Int,
)

private data class CategoryApp(
    val packageName: String,
    val name: String,
    val icon: Drawable,
)

private enum class CategoryProblem {
    APP_REQUIRED,
    PUBLIC_ACCESS_DISABLED,
    UNAVAILABLE,
}

private fun isAppLauncherInstalled(context: Context): Boolean = try {
    context.packageManager.getApplicationInfo(APPLAUNCHER_PACKAGE, 0)
    true
} catch (_: android.content.pm.PackageManager.NameNotFoundException) {
    false
}

private sealed interface CategoryLoadState {
    data object Loading : CategoryLoadState
    data class Ready(val categories: List<AppCategory>) : CategoryLoadState
    data class Failed(val problem: CategoryProblem) : CategoryLoadState
}

class AppLauncherCategoryActivity : ComponentActivity() {

    companion object {
        fun launch(context: Context) {
            context.startActivity(Intent(context, AppLauncherCategoryActivity::class.java))
        }
    }

    private var loadState by mutableStateOf<CategoryLoadState>(CategoryLoadState.Loading)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        loadCategories()
        setContent {
            LawnchairTheme {
                EdgeToEdge()
                CategoryBrowserScreen(
                    loadState = loadState,
                    onRefresh = ::loadCategories,
                    onOpenAppLauncher = ::openAppLauncher,
                    onOpenAppLauncherRepository = ::openAppLauncherRepository,
                    onLaunchApp = { packageName -> launchApp(packageName) },
                )
            }
        }
    }

    private fun loadCategories() {
        loadState = CategoryLoadState.Loading
        lifecycleScope.launch {
            loadState = withContext(Dispatchers.IO) {
                if (!isAppLauncherInstalled(this@AppLauncherCategoryActivity)) {
                    return@withContext CategoryLoadState.Failed(CategoryProblem.APP_REQUIRED)
                }
                try {
                    CategoryLoadState.Ready(readCategories())
                } catch (error: SecurityException) {
                    CategoryLoadState.Failed(CategoryProblem.PUBLIC_ACCESS_DISABLED)
                } catch (error: Exception) {
                    CategoryLoadState.Failed(CategoryProblem.UNAVAILABLE)
                }
            }
        }
    }

    private fun readCategories(): List<AppCategory> {
        val cursor = contentResolver.query(CATEGORIES_URI, null, null, null, null)
            ?: throw IllegalStateException("AppLauncher+ returned no category data")
        return cursor.use {
            val idColumn = it.getColumnIndexOrThrow("_id")
            val nameColumn = it.getColumnIndexOrThrow("name")
            val keyColumn = it.getColumnIndexOrThrow("key")
            val countColumn = it.getColumnIndexOrThrow("app_count")
            buildList {
                while (it.moveToNext()) {
                    add(
                        AppCategory(
                            id = it.getLong(idColumn),
                            name = it.getString(nameColumn).orEmpty(),
                            key = it.getString(keyColumn).orEmpty(),
                            appCount = it.getInt(countColumn),
                        ),
                    )
                }
            }
        }
    }

    private fun launchApp(packageName: String) {
        packageManager.getLaunchIntentForPackage(packageName)?.let(::startActivity)
    }

    private fun openAppLauncher() {
        packageManager.getLaunchIntentForPackage(APPLAUNCHER_PACKAGE)?.let(::startActivity)
    }

    private fun openAppLauncherRepository() {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(APPLAUNCHER_REPOSITORY_URL)))
    }
}

@Composable
private fun CategoryBrowserScreen(
    loadState: CategoryLoadState,
    onRefresh: () -> Unit,
    onOpenAppLauncher: () -> Unit,
    onOpenAppLauncherRepository: () -> Unit,
    onLaunchApp: (String) -> Unit,
) {
    var selectedCategory by remember { mutableStateOf<AppCategory?>(null) }
    var searchText by rememberSaveable { mutableStateOf("") }
    var showGames by rememberSaveable { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<CategoryApp>?>(null) }
    var appLoadError by remember { mutableStateOf<CategoryProblem?>(null) }
    var appRefresh by remember { mutableStateOf(0) }
    val context = LocalContext.current

    BackHandler(enabled = selectedCategory != null) {
        selectedCategory = null
        searchText = ""
        apps = null
        appLoadError = null
    }

    LaunchedEffect(selectedCategory?.id, appRefresh) {
        val category = selectedCategory ?: return@LaunchedEffect
        apps = null
        appLoadError = null
        try {
            if (!isAppLauncherInstalled(context)) {
                appLoadError = CategoryProblem.APP_REQUIRED
                return@LaunchedEffect
            }
            apps = withContext(Dispatchers.IO) {
                val cursor = context.contentResolver.query(
                    Uri.parse("content://$CATEGORY_PROVIDER_AUTHORITY/apps/${category.id}"),
                    null,
                    null,
                    null,
                    null,
                ) ?: throw IllegalStateException("AppLauncher+ returned no app data")
                cursor.use {
                    val packageColumn = it.getColumnIndexOrThrow("package")
                    val nameColumn = it.getColumnIndexOrThrow("name")
                    buildList {
                        while (it.moveToNext()) {
                            val packageName = it.getString(packageColumn) ?: continue
                            if (context.packageManager.getLaunchIntentForPackage(packageName) == null) continue
                            val icon = try {
                                context.packageManager.getApplicationIcon(packageName)
                            } catch (_: Exception) {
                                continue
                            }
                            add(CategoryApp(packageName, it.getString(nameColumn).orEmpty(), icon))
                        }
                    }
                }
            }
        } catch (error: SecurityException) {
            appLoadError = CategoryProblem.PUBLIC_ACCESS_DISABLED
        } catch (error: Exception) {
            appLoadError = CategoryProblem.UNAVAILABLE
        }
    }

    val swipeThreshold = with(LocalDensity.current) { 32.dp.toPx() }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(selectedCategory, loadState) {
                if (selectedCategory == null && loadState is CategoryLoadState.Ready) {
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
                                showGames = totalX < 0f
                                switched = true
                            }
                            if (switched) change.consume()
                            if (!switched && kotlin.math.abs(totalY) >= swipeThreshold &&
                                kotlin.math.abs(totalY) > kotlin.math.abs(totalX) * 1.2f
                            ) {
                                return@awaitEachGesture
                            }
                        }
                    }
                }
            },
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectedCategory != null) {
                    TextButton(
                        onClick = {
                            selectedCategory = null
                            searchText = ""
                            apps = null
                            appLoadError = null
                        },
                    ) {
                        Text(stringResource(R.string.applauncher_categories_back))
                    }
                }
                Text(
                    text = selectedCategory?.name ?: stringResource(R.string.applauncher_categories_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (selectedCategory == null) {
                    TextButton(onClick = onRefresh) {
                        Text(stringResource(R.string.applauncher_categories_refresh))
                    }
                }
            }

            if (selectedCategory == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = !showGames,
                        onClick = { showGames = false },
                        label = { Text(stringResource(R.string.applauncher_categories_apps)) },
                    )
                    Spacer(modifier = Modifier.size(12.dp))
                    FilterChip(
                        selected = showGames,
                        onClick = { showGames = true },
                        label = { Text(stringResource(R.string.applauncher_categories_games)) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when {
                appLoadError != null -> CategoryErrorContent(
                    problem = appLoadError!!,
                    onOpenAppLauncher = onOpenAppLauncher,
                    onOpenAppLauncherRepository = onOpenAppLauncherRepository,
                    onRetry = { appRefresh++ },
                )

                selectedCategory != null && apps == null -> CenteredContent {
                    CircularProgressIndicator()
                }

                selectedCategory != null -> {
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        label = { Text(stringResource(R.string.applauncher_categories_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val visibleApps = apps.orEmpty().filter {
                        it.name.contains(searchText, ignoreCase = true)
                    }
                    if (visibleApps.isEmpty()) {
                        CenteredContent {
                            Text(stringResource(R.string.applauncher_categories_no_apps))
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 128.dp),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(visibleApps, key = { it.packageName }) { app ->
                                AppCard(app = app, onClick = { onLaunchApp(app.packageName) })
                            }
                        }
                    }
                }

                loadState is CategoryLoadState.Loading -> CenteredContent {
                    CircularProgressIndicator()
                }

                loadState is CategoryLoadState.Failed -> CategoryErrorContent(
                    problem = loadState.problem,
                    onOpenAppLauncher = onOpenAppLauncher,
                    onOpenAppLauncherRepository = onOpenAppLauncherRepository,
                    onRetry = onRefresh,
                )

                loadState is CategoryLoadState.Ready -> {
                    val categories = loadState.categories.filter { category ->
                        category.key.contains("GAME", ignoreCase = true) == showGames
                    }
                    if (categories.isEmpty()) {
                        CenteredContent {
                            Text(
                                stringResource(
                                    if (showGames) {
                                        R.string.applauncher_categories_no_games
                                    } else {
                                        R.string.applauncher_categories_empty
                                    },
                                ),
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 176.dp),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(categories, key = { it.id }) { category ->
                                CategoryCard(category = category) {
                                    selectedCategory = category
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(category: AppCategory, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(112.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CategoryIcon(category.key)
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = pluralStringResource(
                        R.plurals.applauncher_categories_app_count,
                        category.appCount,
                        category.appCount,
                    ),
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
        "ART_AND_DESIGN", "PERSONALIZATION" -> Icons.Filled.Brush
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
        "MAPS_AND_NAVIGATION" -> Icons.Filled.Map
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
        "GAME_CASINO" -> Icons.Filled.Casino
        "GAME_CASUAL" -> Icons.Filled.BubbleChart
        "GAME_PUZZLE" -> Icons.Filled.Extension
        "GAME_RACING" -> Icons.Filled.SportsMotorsports
        "GAME_ROLE_PLAYING" -> Icons.Filled.Shield
        "GAME_SIMULATION" -> Icons.Filled.PrecisionManufacturing
        "GAME_STRATEGY" -> Icons.Filled.Psychology
        "GAME_TRIVIA" -> Icons.Filled.Quiz
        "GAME_WORD" -> Icons.Filled.TextFields
        "--RECENT--" -> Icons.Filled.History
        "--FREQUENT--" -> Icons.Filled.LocalFireDepartment
        else -> Icons.Filled.Category
    }

    Box(
        modifier = Modifier
            .size(44.dp)
            .background(Brush.linearGradient(colors), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun AppCard(app: CategoryApp, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = rememberDrawablePainter(drawable = app.icon),
                contentDescription = app.name,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = app.name,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CategoryErrorContent(
    problem: CategoryProblem,
    onOpenAppLauncher: () -> Unit,
    onOpenAppLauncherRepository: () -> Unit,
    onRetry: () -> Unit,
) {
    val message = when (problem) {
        CategoryProblem.APP_REQUIRED -> stringResource(R.string.applauncher_categories_required)
        CategoryProblem.PUBLIC_ACCESS_DISABLED -> stringResource(R.string.applauncher_categories_access_disabled)
        CategoryProblem.UNAVAILABLE -> stringResource(R.string.applauncher_categories_unavailable)
    }
    CenteredContent {
        Text(text = message, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(12.dp))
        if (problem == CategoryProblem.APP_REQUIRED) {
            Button(onClick = onOpenAppLauncherRepository) {
                Text(stringResource(R.string.applauncher_categories_get_app))
            }
        } else {
            Button(onClick = onOpenAppLauncher) {
                Text(stringResource(R.string.applauncher_categories_open_app))
            }
        }
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.applauncher_categories_retry))
        }
    }
}

@Composable
private fun CenteredContent(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            content()
        }
    }
}
