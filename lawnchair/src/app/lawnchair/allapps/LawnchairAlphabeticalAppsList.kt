package app.lawnchair.allapps

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.lawnchair.data.folder.FolderEntry
import app.lawnchair.data.folder.model.FolderViewModel
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.util.categorizeAppsWithSystemAndGoogle
import app.lawnchair.util.observeOnce
import com.android.launcher3.InvariantDeviceProfile.OnIDPChangeListener
import com.android.launcher3.R
import com.android.launcher3.allapps.AllAppsStore
import com.android.launcher3.allapps.AlphabeticalAppsList
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.allapps.PrivateProfileManager
import com.android.launcher3.allapps.WorkProfileManager
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.views.ActivityContext
import com.patrykmichalik.opto.core.onEach
import java.util.function.Predicate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Suppress("SYNTHETIC_PROPERTY_WITHOUT_JAVA_ORIGIN")
class LawnchairAlphabeticalAppsList<T>(
    private val context: T,
    private val appsStore: AllAppsStore<T>,
    workProfileManager: WorkProfileManager?,
    privateProfileManager: PrivateProfileManager?,
) : AlphabeticalAppsList<T>(context, appsStore, workProfileManager, privateProfileManager),
    OnIDPChangeListener,
    DefaultLifecycleObserver
    where T : Context, T : ActivityContext {

    private var hiddenApps: Set<String> = setOf()
    private val prefs2 = PreferenceManager2.getInstance(context)
    private val prefs = PreferenceManager.getInstance(context)

    private val viewModel = FolderViewModel(context.applicationContext as Application)
    private val folderList = mutableListOf<FolderEntry>()
    private val filteredList = mutableListOf<AppInfo>()
    private val pendingKeyUpdates = mutableSetOf<String>()
    private var appLauncherCategoryPackages: Map<String, Set<String>> = emptyMap()
    private var appLauncherCategoriesLoaded = false
    private var useAppLauncherSource = false

    init {
        context.deviceProfile.inv.addOnChangeListener(this)
        context.lifecycle.addObserver(this)
        try {
            prefs2.hiddenApps.onEach(launchIn = context.lifecycleScope) {
                hiddenApps = it
                onAppsUpdated()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to initialize hidden apps", t)
        }
        observeFolders()
        prefs2.drawerCategorySource.onEach(launchIn = context.lifecycleScope) { source ->
            useAppLauncherSource = source == CATEGORY_SOURCE_APPLAUNCHER
            appLauncherCategoriesLoaded = false
            appLauncherCategoryPackages = emptyMap()
            if (useAppLauncherSource) {
                context.lifecycleScope.launch {
                    appLauncherCategoryPackages = withContext(Dispatchers.IO) {
                        readAppLauncherCategoryPackages()
                    }
                    appLauncherCategoriesLoaded = true
                    onAppsUpdated()
                }
            } else {
                onAppsUpdated()
            }
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        context.deviceProfile.inv.removeOnChangeListener(this)
    }

    private fun observeFolders() {
        viewModel.folders.observeOnce(context) { folders ->
            if (folders != null) {
                folderList.clear()
                folderList.addAll(folders)
                pendingKeyUpdates.clear()
                updateAdapterItems()
            }
        }
    }

    override fun updateItemFilter(itemFilter: Predicate<ItemInfo>?) {
        mItemFilter = Predicate { info ->
            require(info is AppInfo) { "`info` must be an instance of `AppInfo`." }
            val componentKey = info.toComponentKey().toString()
            (itemFilter?.test(info) != false) && !hiddenApps.contains(componentKey)
        }
        onAppsUpdated()
    }

    override fun addAppsWithSections(appList: List<AppInfo?>?, startPosition: Int): Int {
        if (appList.isNullOrEmpty()) return startPosition
        val drawerLayout = prefs.drawerLayout.get()
        filteredList.clear()
        var position = startPosition

        // Show app drawer folders only on main profile, to prevent state complexity
        if (isWorkOrPrivateSpace(appList)) return super.addAppsWithSections(appList, position)

        if (drawerLayout != PreferenceManager.DRAWER_LAYOUT_STANDARD) {
            val validApps = appList.mapNotNull { it }
            val finalCategorizedApps = if (useAppLauncherSource && appLauncherCategoriesLoaded) {
                categorizeByAppLauncher(validApps)
            } else {
                categorizeAppsWithSystemAndGoogle(validApps, context)
            }

            finalCategorizedApps.forEach { (category, apps) ->
                if (drawerLayout == PreferenceManager.DRAWER_LAYOUT_CATEGORIES || apps.size > 1) {
                    val folderInfo = FolderInfo().apply {
                        title = category
                        apps.forEach { add(it) }
                    }
                    mAdapterItems.add(AdapterItem.asFolder(folderInfo))
                } else {
                    mAdapterItems.add(AdapterItem.asApp(apps.first()))
                }
                position++
            }
            if (drawerLayout == PreferenceManager.DRAWER_LAYOUT_CATEGORIES) {
                val allAppsFolder = FolderInfo().apply {
                    title = context.getString(R.string.all_apps_button_label)
                    validApps.forEach { add(AppInfo(it)) }
                }
                mAdapterItems.add(AdapterItem.asFolder(allAppsFolder))
                position++
            }
        } else {
            folderList.forEach { folderEntry ->
                val resolvedApps = folderEntry.itemComponentKeys.mapNotNull { keyString ->
                    val componentKey = ComponentKey.fromString(keyString) ?: return@mapNotNull null
                    appsStore.getApp(componentKey) ?: findReplacement(componentKey)?.also { app ->
                        if (pendingKeyUpdates.add("${folderEntry.id}/$keyString")) {
                            viewModel.replaceStaleKey(folderEntry.id, keyString, app.toComponentKey().toString())
                        }
                    }
                }.distinct()

                val minFolderSize = if (prefs.hideSingleAppFolders.get()) 2 else 1
                if (resolvedApps.size >= minFolderSize) {
                    val folderInfo = FolderInfo().apply {
                        id = folderEntry.id
                        title = folderEntry.title
                        resolvedApps.forEach { add(it) }
                    }
                    mAdapterItems.add(AdapterItem.asFolder(folderInfo))
                    position++

                    if (prefs.folderApps.get()) {
                        filteredList.addAll(resolvedApps)
                    }
                }
            }
            val remainingApps = appList.filterNot { app -> filteredList.contains(app) && prefs.folderApps.get() }
            position = super.addAppsWithSections(remainingApps, position)
        }

        return position
    }

    private fun readAppLauncherCategoryPackages(): Map<String, Set<String>> = try {
        context.packageManager.getApplicationInfo(APPLAUNCHER_PACKAGE, 0)
        val categoriesCursor = context.contentResolver.query(CATEGORIES_URI, null, null, null, null)
            ?: return emptyMap()
        categoriesCursor.use { categories ->
            val idColumn = categories.getColumnIndexOrThrow("_id")
            val nameColumn = categories.getColumnIndexOrThrow("name")
            buildMap {
                while (categories.moveToNext()) {
                    val categoryId = categories.getLong(idColumn)
                    val categoryName = categories.getString(nameColumn)?.trim().orEmpty()
                    if (categoryName.isEmpty()) continue
                    val appsCursor = context.contentResolver.query(
                        Uri.parse("content://$CATEGORY_PROVIDER_AUTHORITY/apps/$categoryId"),
                        null,
                        null,
                        null,
                        null,
                    ) ?: continue
                    val packages = appsCursor.use { apps ->
                        val packageColumn = apps.getColumnIndex("package")
                        if (packageColumn < 0) return@use emptySet()
                        buildSet {
                            while (apps.moveToNext()) {
                                apps.getString(packageColumn)?.let(::add)
                            }
                        }
                    }
                    if (packages.isNotEmpty()) put(categoryName, packages)
                }
            }
        }
    } catch (t: Throwable) {
        Log.w(TAG, "Unable to read AppLauncher+ categories; using Flowerpot fallback", t)
        emptyMap()
    }

    private fun categorizeByAppLauncher(apps: List<AppInfo>): Map<String, List<AppInfo>> {
        if (appLauncherCategoryPackages.isEmpty()) {
            return categorizeAppsWithSystemAndGoogle(apps, context)
        }
        val remaining = apps.toMutableList()
        val groups = linkedMapOf<String, List<AppInfo>>()
        appLauncherCategoryPackages.forEach { (category, packages) ->
            val members = remaining.filter { it.targetPackage?.let(packages::contains) == true }
            if (members.isNotEmpty()) {
                groups[category] = members
                remaining.removeAll(members.toSet())
            }
        }
        if (remaining.isNotEmpty()) groups[context.getString(R.string.others_category_label)] = remaining
        return groups
    }

    private companion object {
        const val TAG = "LawnchairAppsList"
        const val APPLAUNCHER_PACKAGE = "com.altlimit.applauncher"
        const val CATEGORY_PROVIDER_AUTHORITY = "com.altlimit.applauncher.categorybridge"
        const val CATEGORY_SOURCE_APPLAUNCHER = "applauncher"
        val CATEGORIES_URI = Uri.parse("content://$CATEGORY_PROVIDER_AUTHORITY/categories")
    }

    private fun findReplacement(key: ComponentKey): AppInfo? = appsStore.apps.singleOrNull {
        it.user == key.user && it.componentName?.packageName == key.componentName.packageName
    }

    override fun onIdpChanged(modelPropertiesChanged: Boolean) {
        onAppsUpdated()
    }
}
