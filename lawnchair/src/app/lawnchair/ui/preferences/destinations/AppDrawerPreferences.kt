/*
 * Copyright 2021, Lawnchair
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

package app.lawnchair.ui.preferences.destinations

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.preferences.PreferenceAdapter
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.AppDrawerHapticFeedbackPreference
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.colorpreference.ColorPreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SliderPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreferencePreviewCard
import app.lawnchair.ui.preferences.components.layout.PreferenceGroupHeading
import app.lawnchair.ui.preferences.components.controls.WarningPreference
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.navigation.AppDrawerHiddenApps
import app.lawnchair.ui.preferences.navigation.Predictions
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class AppLauncherSourceAvailability {
    CHECKING,
    AVAILABLE,
    NOT_INSTALLED,
    PROVIDER_UNAVAILABLE,
    DATA_SHARING_UNAVAILABLE,
}

private suspend fun checkAppLauncherSource(context: Context): AppLauncherSourceAvailability =
    withContext(Dispatchers.IO) {
        try {
            context.packageManager.getApplicationInfo(APPLAUNCHER_PACKAGE, 0)
            val cursor = context.contentResolver.query(APPLAUNCHER_CATEGORIES_URI, null, null, null, null)
                ?: return@withContext AppLauncherSourceAvailability.PROVIDER_UNAVAILABLE
            cursor.close()
            AppLauncherSourceAvailability.AVAILABLE
        } catch (_: PackageManager.NameNotFoundException) {
            AppLauncherSourceAvailability.NOT_INSTALLED
        } catch (_: SecurityException) {
            AppLauncherSourceAvailability.DATA_SHARING_UNAVAILABLE
        } catch (_: Exception) {
            AppLauncherSourceAvailability.PROVIDER_UNAVAILABLE
        }
    }

private const val APPLAUNCHER_PACKAGE = "com.altlimit.applauncher"
private const val APPLAUNCHER_FORK_URL = "https://github.com/nascentt/applauncher"

private fun openAppLauncherFork(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(APPLAUNCHER_FORK_URL))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
private val APPLAUNCHER_CATEGORIES_URI = Uri.parse(
    "content://com.altlimit.applauncher.categorybridge/categories",
)

object AppDrawerRoutes {
    const val HIDDEN_APPS = "hiddenApps"
}

@Composable
fun AppDrawerPreferences(
    modifier: Modifier = Modifier,
) {
    val prefs = preferenceManager()
    val prefs2 = preferenceManager2()
    val context = LocalContext.current
    val resources = context.resources
    val isFoldable = InvariantDeviceProfile.deviceType == InvariantDeviceProfile.TYPE_MULTI_DISPLAY

    PreferenceLayout(
        label = stringResource(id = R.string.app_drawer_label),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        val drawerLayoutAdapter = prefs.drawerLayout.getAdapter()
        val drawerLayout = drawerLayoutAdapter.state.value
        val categorySourceAdapter = prefs2.drawerCategorySource.getAdapter()
        var appLauncherAvailability by remember {
            mutableStateOf(AppLauncherSourceAvailability.CHECKING)
        }
        LaunchedEffect(context) {
            appLauncherAvailability = checkAppLauncherSource(context)
        }
        Column {
            DrawerLayoutSelector(adapter = drawerLayoutAdapter)
            ExpandAndShrink(visible = drawerLayout == "caddy") {
                AppDrawerFolderPreferenceItem()
            }
            ExpandAndShrink(visible = drawerLayout != "standard") {
                PreferenceGroup {
                    ListPreference(
                        adapter = categorySourceAdapter,
                        label = stringResource(R.string.drawer_category_source),
                        entries = listOf(
                            ListPreferenceEntry("flowerpot") {
                                stringResource(R.string.drawer_category_source_flowerpot)
                            },
                            ListPreferenceEntry(
                                "applauncher",
                                enabled = appLauncherAvailability == AppLauncherSourceAvailability.AVAILABLE,
                            ) {
                                stringResource(R.string.drawer_category_source_applauncher)
                            },
                        ),
                    )
                    when (appLauncherAvailability) {
                        AppLauncherSourceAvailability.AVAILABLE -> Unit
                        AppLauncherSourceAvailability.CHECKING -> WarningPreference(
                            text = stringResource(R.string.drawer_category_source_applauncher_checking),
                        )
                        AppLauncherSourceAvailability.NOT_INSTALLED -> {
                            WarningPreference(
                                text = stringResource(R.string.drawer_category_source_applauncher_unavailable),
                            )
                            TextButton(onClick = { openAppLauncherFork(context) }) {
                                Text(stringResource(R.string.drawer_categories_get_applauncher_fork))
                            }
                        }
                        AppLauncherSourceAvailability.PROVIDER_UNAVAILABLE -> {
                            WarningPreference(
                                text = stringResource(R.string.drawer_category_source_applauncher_provider_unavailable),
                            )
                            TextButton(onClick = { openAppLauncherFork(context) }) {
                                Text(stringResource(R.string.drawer_categories_get_applauncher_fork))
                            }
                        }
                        AppLauncherSourceAvailability.DATA_SHARING_UNAVAILABLE -> WarningPreference(
                            text = stringResource(R.string.drawer_category_source_applauncher_not_shared),
                        )
                    }
                }
            }
        }
        val hiddenApps = prefs2.hiddenApps.getAdapter().state.value
        PreferenceGroup(heading = stringResource(id = R.string.general_label)) {
            NavigationActionPreference(
                label = stringResource(id = R.string.hidden_apps_label),
                destination = AppDrawerHiddenApps,
                subtitle = resources.getQuantityString(R.plurals.apps_count, hiddenApps.size, hiddenApps.size),
            )
            SearchBarPreference(SearchRoute.DRAWER_SEARCH, showLabel = false)
            NavigationActionPreference(
                label = stringResource(R.string.suggestion_pref_screen_title),
                destination = Predictions,
            )
            AppDrawerHapticFeedbackPreference()
        }
        PreferenceGroup(heading = stringResource(R.string.style)) {
            ColorPreference(preference = prefs2.appDrawerBackgroundColor)
            SliderPreference(
                label = stringResource(id = R.string.background_opacity),
                adapter = prefs.drawerOpacity.getAdapter(),
                step = 0.1f,
                valueRange = 0F..1F,
                showAsPercentage = true,
            )
            ColorPreference(preference = prefs2.workProfileTabBackgroundColor)
            SwitchPreference(
                label = stringResource(id = R.string.work_profile_tab_container_background_label),
                adapter = prefs2.workProfileTabContainerBackground.getAdapter(),
            )
            SwitchPreference(
                label = stringResource(id = R.string.pref_all_apps_search_bar_background),
                adapter = prefs2.appDrawerSearchBarBackground.getAdapter(),
            )
        }
        PreferenceGroup(heading = stringResource(id = R.string.grid)) {
            SwitchPreference(
                label = stringResource(id = R.string.horizontal_paged_app_drawer),
                adapter = prefs2.horizontalPagedAppDrawer.getAdapter(),
            )
            val drawerColumnsAdapter = prefs2.drawerColumns.getAdapter()
            val drawerColumnsUnfoldedAdapter = prefs2.drawerColumnsUnfolded.getAdapter()
            if (isFoldable) {
                SliderPreference(
                    label = stringResource(id = R.string.state_folded, stringResource(id = R.string.app_drawer_columns)),
                    adapter = drawerColumnsAdapter,
                    step = 1,
                    valueRange = 3..10,
                )
                SliderPreference(
                    label = stringResource(id = R.string.state_unfolded, stringResource(id = R.string.app_drawer_columns)),
                    adapter = drawerColumnsUnfoldedAdapter,
                    step = 1,
                    valueRange = 3..10,
                )
                ExpandAndShrink(
                    visible = drawerColumnsAdapter.state.value > drawerColumnsUnfoldedAdapter.state.value,
                ) {
                    WarningPreference(
                        text = stringResource(id = R.string.foldable_columns_error),
                    )
                }
            } else {
                SliderPreference(
                    label = stringResource(id = R.string.app_drawer_columns),
                    adapter = drawerColumnsAdapter,
                    step = 1,
                    valueRange = 3..10,
                )
            }
            SliderPreference(
                adapter = prefs2.drawerCellHeightFactor.getAdapter(),
                label = stringResource(id = R.string.row_height_label),
                valueRange = 0.3F..1.5F,
                step = 0.1F,
                showAsPercentage = true,
            )
            SliderPreference(
                adapter = prefs2.drawerLeftRightMarginFactor.getAdapter(),
                label = stringResource(id = R.string.app_drawer_indent_label),
                valueRange = 0.0F..1.5F,
                step = 0.05F,
                showAsPercentage = true,
            )
            SliderPreference(
                adapter = prefs2.drawerPaddingTopFactor.getAdapter(),
                label = stringResource(id = R.string.top_padding_label),
                valueRange = 1.0F..2.0F,
                step = 0.05F,
                showAsPercentage = true,
            )
        }
        val showDrawerLabels = prefs2.showIconLabelsInDrawer.getAdapter()
        PreferenceGroup(heading = stringResource(id = R.string.icons)) {
            SliderPreference(
                label = stringResource(id = R.string.icon_sizes),
                adapter = prefs2.drawerIconSizeFactor.getAdapter(),
                step = 0.1f,
                valueRange = 0.5F..1.5F,
                showAsPercentage = true,
            )
            SwitchPreference(
                adapter = showDrawerLabels,
                label = stringResource(id = R.string.show_labels),
            )
            ExpandAndShrink(
                visible = showDrawerLabels.state.value,
            ) {
                SliderPreference(
                    label = stringResource(id = R.string.label_size),
                    adapter = prefs2.drawerIconLabelSizeFactor.getAdapter(),
                    step = 0.1F,
                    valueRange = 0.5F..1.5F,
                    showAsPercentage = true,
                )
            }
            ExpandAndShrink(
                visible = showDrawerLabels.state.value,
            ) {
                SwitchPreference(
                    adapter = prefs2.twoLineAllApps.getAdapter(),
                    label = stringResource(R.string.twoline_label),
                )
            }
        }
        PreferenceGroup(heading = stringResource(id = R.string.advanced)) {
            SwitchPreference(
                label = stringResource(id = R.string.pref_all_apps_remember_position_title),
                description = stringResource(id = R.string.pref_all_apps_remember_position_description),
                adapter = prefs2.rememberPosition.getAdapter(),
            )
            SwitchPreference(
                label = stringResource(id = R.string.pref_all_apps_show_scrollbar_title),
                adapter = prefs2.showScrollbar.getAdapter(),
            )
        }
    }
}

@Composable
private fun DrawerLayoutSelector(adapter: PreferenceAdapter<String>) {
    val selectedLayout = adapter.state.value
    PreferenceGroupHeading(stringResource(R.string.layout))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        listOf(
            "standard" to R.string.drawer_layout_standard,
            "caddy" to R.string.caddy_beta,
            "categories" to R.string.drawer_layout_categories,
        ).forEach { (layout, label) ->
            SwitchPreferencePreviewCard(
                label = stringResource(label),
                isSelected = selectedLayout == layout,
                onClick = { adapter.onChange(layout) },
            ) {
                DrawerLayoutPreview(layout)
            }
        }
    }
}

@Composable
private fun DrawerLayoutPreview(layout: String) {
    val previewColor = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = Modifier
            .height(24.dp)
            .fillMaxWidth(0.8f)
            .background(previewColor, RoundedCornerShape(16.dp)),
    )
    when (layout) {
        "standard" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) { PreviewAppIcon(size = 20.dp) }
        }
        "caddy" -> Row(horizontalArrangement = Arrangement.SpaceBetween) {
            repeat(2) {
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    repeat(2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(2) { PreviewAppIcon(size = 16.dp) }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
            }
        }
        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(3) {
                    Column(
                        modifier = Modifier
                            .background(previewColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .padding(5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            PreviewAppIcon(size = 12.dp)
                            PreviewAppIcon(size = 12.dp)
                        }
                        Box(
                            Modifier
                                .width(25.dp)
                                .height(4.dp)
                                .background(previewColor, RoundedCornerShape(3.dp)),
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(5) { PreviewAppIcon(size = 13.dp) }
            }
        }
    }
}

@Composable
private fun PreviewAppIcon(size: androidx.compose.ui.unit.Dp = 18.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
    )
}
