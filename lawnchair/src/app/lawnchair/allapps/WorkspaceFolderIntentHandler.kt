package app.lawnchair.allapps

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.util.Log
import android.widget.Toast
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.LauncherIcons
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.WorkspaceItemInfo
import app.lawnchair.deck.AddFoldersWithItemsTask
import com.android.launcher3.R
import java.util.Locale

/** Public intent endpoints for creating native workspace folders after user confirmation. */
object WorkspaceFolderIntentHandler {
    private const val APP_LAUNCHER_PACKAGE = "com.altlimit.applauncher"
    private const val CATEGORY_PROVIDER = "com.altlimit.applauncher.categorybridge"
    private const val MAX_CATEGORIES = 50

    @JvmStatic
    fun handle(context: Context, request: Intent): Boolean {
        val isEmptyFolder = request.action == Launcher.ACTION_CREATE_EMPTY_FOLDER
        val isCategoriesFolder = request.action == Launcher.ACTION_CREATE_CATEGORIES_FOLDER
        if (!isEmptyFolder && !isCategoriesFolder) return false

        val folderName = request.getStringExtra(Launcher.EXTRA_FOLDER_NAME)
            ?.replace('\n', ' ')
            ?.replace('\r', ' ')
            ?.trim()
            ?.take(48)
            ?.takeIf(String::isNotEmpty)
            ?: context.getString(if (isCategoriesFolder) R.string.drawer_categories_folder_name else R.string.drawer_empty_folder_name)

        try {
            val folder = FolderInfo().apply { title = folderName }
            val shortcuts = if (isCategoriesFolder) buildCategoryShortcuts(context) else emptyList()
            if (isCategoriesFolder && shortcuts.isEmpty()) {
                Toast.makeText(context, R.string.drawer_categories_folder_unavailable, Toast.LENGTH_LONG).show()
                return true
            }
            shortcuts.forEach(folder::add)
            val names = shortcuts.map { it.title?.toString().orEmpty() }
            val summary = if (names.isEmpty()) {
                context.getString(R.string.drawer_empty_folder_confirm, folderName)
            } else {
                context.getString(R.string.drawer_categories_folder_confirm, folderName, names.take(8).joinToString("\n• ")) +
                    if (names.size > 8) "\n… ${names.size - 8} more" else ""
            }
            AlertDialog.Builder(context)
                .setTitle(R.string.drawer_create_folder_title)
                .setMessage(summary)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.drawer_create_folder_action) { _, _ ->
                    LauncherAppState.getInstance(context).model.enqueueModelUpdateTask(
                        AddFoldersWithItemsTask(listOf(folder)) {
                            Toast.makeText(context, R.string.drawer_folder_created, Toast.LENGTH_LONG).show()
                        },
                    )
                }
                .show()
        } catch (error: Exception) {
            Log.e("WorkspaceFolderIntent", "Folder creation request failed", error)
            val detail = error.localizedMessage?.takeIf(String::isNotBlank).orEmpty()
            Toast.makeText(
                context,
                context.getString(R.string.drawer_folder_create_failed, detail),
                Toast.LENGTH_LONG,
            ).show()
        }
        return true
    }

    private fun buildCategoryShortcuts(context: Context): List<WorkspaceItemInfo> {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(APP_LAUNCHER_PACKAGE)
            ?: return emptyList()
        val categoryUri = Uri.parse("content://$CATEGORY_PROVIDER/categories")
        val categories = context.contentResolver.query(categoryUri, null, null, null, null)
            ?: return emptyList()
        val result = mutableListOf<WorkspaceItemInfo>()
        categories.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow("_id")
            val nameColumn = cursor.getColumnIndexOrThrow("name")
            val keyColumn = cursor.getColumnIndex("key")
            val countColumn = cursor.getColumnIndex("app_count")
            while (cursor.moveToNext() && result.size < MAX_CATEGORIES) {
                if (countColumn >= 0 && cursor.getInt(countColumn) <= 0) continue
                val name = cursor.getString(nameColumn)?.trim().orEmpty()
                if (name.isEmpty()) continue
                val categoryId = cursor.getLong(idColumn)
                val key = if (keyColumn >= 0) cursor.getString(keyColumn).orEmpty() else name
                if (key.startsWith("--")) continue
                val shortcutIntent = Intent(launchIntent).apply {
                    action = Intent.ACTION_MAIN
                    putExtra("category_id", categoryId.toInt())
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                val drawable = loadCategoryIcon(context, key)
                val shortcut = WorkspaceItemInfo().apply {
                    itemType = LauncherSettings.Favorites.ITEM_TYPE_APPLICATION
                    title = name
                    intent = shortcutIntent
                    user = Process.myUserHandle()
                    bitmap = LauncherIcons.obtain(context).use { factory ->
                        factory.createBadgedIconBitmap(
                            drawable,
                            BaseIconFactory.IconOptions().setUser(user),
                        )
                    }
                }
                result += shortcut
            }
        }
        return result
    }

    private fun loadCategoryIcon(context: Context, key: String): android.graphics.drawable.Drawable {
        val packageContext = context.createPackageContext(APP_LAUNCHER_PACKAGE, 0)
        val resourceName = "category_" + key.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        val resourceId = packageContext.resources.getIdentifier(resourceName, "drawable", APP_LAUNCHER_PACKAGE)
        return runCatching {
            if (resourceId != 0) packageContext.resources.getDrawable(resourceId, packageContext.theme)
            else context.packageManager.getApplicationIcon(APP_LAUNCHER_PACKAGE)
        }.getOrElse { context.packageManager.getApplicationIcon(APP_LAUNCHER_PACKAGE) }
    }
}
