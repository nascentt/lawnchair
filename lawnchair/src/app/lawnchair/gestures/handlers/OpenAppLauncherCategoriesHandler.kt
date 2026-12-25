package app.lawnchair.gestures.handlers

import android.content.Context
import app.lawnchair.LawnchairLauncher
import app.lawnchair.applauncher.AppLauncherCategoryActivity

class OpenAppLauncherCategoriesHandler(context: Context) : GestureHandler(context) {
    override suspend fun onTrigger(launcher: LawnchairLauncher) {
        AppLauncherCategoryActivity.launch(launcher)
    }
}
