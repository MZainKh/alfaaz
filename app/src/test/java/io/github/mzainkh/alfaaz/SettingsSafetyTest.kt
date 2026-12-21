package io.github.mzainkh.alfaaz

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import io.github.mzainkh.alfaaz.ui.FilterObscuredTouches
import io.github.mzainkh.alfaaz.ui.SettingsScreen
import io.github.mzainkh.alfaaz.ui.openFirst
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Some phones and Android builds have no screen for one of the system settings Alfaaz links to. Opening one must
 * fall back to the next instead of crashing. And while Settings is open, taps that pass under another app's
 * overlay must not reach it, so an overlay can't trick the user into turning the card on or clearing their data.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SettingsSafetyTest {
    private val app = RuntimeEnvironment.getApplication()

    // Compose screens start activities from their activity.
    private val activity by lazy {
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    }

    private fun handle(action: String) = shadowOf(app.packageManager).addResolveInfoForIntent(
        Intent(action),
        ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = "com.android.settings"; name = action } },
    )

    @Test
    fun noScreenAtAllOpensNothingAndDoesNotCrash() {
        shadowOf(app).checkActivities(true)
        assertFalse(activity.openFirst(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), Intent(Settings.ACTION_SETTINGS)))
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test
    fun aMissingScreenFallsBackToTheNext() {
        shadowOf(app).checkActivities(true)
        handle(Settings.ACTION_SETTINGS)
        assertTrue(activity.openFirst(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), Intent(Settings.ACTION_SETTINGS)))
        assertEquals(Settings.ACTION_SETTINGS, shadowOf(activity).nextStartedActivity.action)
    }

    @Test
    fun obscuredTouchesAreFilteredOnlyWhileShown() {
        var shown by mutableStateOf(true)
        lateinit var view: View
        activity.setContent {
            view = LocalView.current
            if (shown) FilterObscuredTouches()
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(view.filterTouchesWhenObscured)
        shown = false
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(view.filterTouchesWhenObscured)
    }

    /** Shows the Settings screen and returns the view that draws it. */
    private fun showSettings(): View {
        activity.setContent { SettingsScreen(io.github.mzainkh.alfaaz.Settings(activity), hasAccess = true, onBack = {}) }
        shadowOf(Looper.getMainLooper()).idle()
        return (activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup).getChildAt(0)
    }

    /** The clickable row titled [title]. A node keeps the state it was read with, so look again after a click. */
    private fun row(root: View, title: Int): SemanticsNode {
        fun find(node: SemanticsNode): SemanticsNode? =
            node.takeIf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == activity.getString(title) } == true }
                ?: node.children.firstNotNullOfOrNull(::find)
        return generateSequence(find((root as RootForTest).semanticsOwner.unmergedRootSemanticsNode)) { it.parent }
            .first { SemanticsActions.OnClick in it.config }
    }

    private fun click(row: SemanticsNode) {
        row.config[SemanticsActions.OnClick].action!!.invoke()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** TalkBack should say the row expands and collapses, not that it is a checkbox. */
    @Test
    fun theHeadUnitRowExpandsAndCollapses() {
        val root = showSettings()
        val folded = row(root, R.string.help_dhu_title)
        assertFalse(SemanticsProperties.ToggleableState in folded.config)
        assertTrue(SemanticsActions.Expand in folded.config)
        assertFalse(SemanticsActions.Collapse in folded.config)
        click(folded)
        val open = row(root, R.string.help_dhu_title)
        assertTrue(SemanticsActions.Collapse in open.config)
        assertFalse(SemanticsActions.Expand in open.config)
    }

    @Test
    fun rowsThatOpenSomethingAreButtons() {
        val root = showSettings()
        listOf(R.string.setting_clear, R.string.setting_language).forEach {
            assertEquals(activity.getString(it), Role.Button, row(root, it).config.getOrNull(SemanticsProperties.Role))
        }
    }

    /** A confirmation dialog is its own window, so the screen's filter doesn't cover its buttons. */
    @Test
    fun theClearConfirmationFiltersObscuredTouchesToo() {
        val root = showSettings()
        assertTrue(root.filterTouchesWhenObscured)
        click(row(root, R.string.setting_clear))
        val dialog = ShadowDialog.getLatestDialog()
        assertTrue(dialog.isShowing)
        fun views(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { views(g.getChildAt(it)) } } ?: emptyList())
        assertTrue(views(dialog.window!!.decorView).any { it.filterTouchesWhenObscured })
    }
}
