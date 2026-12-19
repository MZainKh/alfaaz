package io.github.mzainkh.alfaaz

import android.content.ComponentName
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import io.github.mzainkh.alfaaz.media.MediaSessionListenerService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** What a new user meets: why Alfaaz needs notification access and how to turn it on, until it is on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp")
class WelcomeTest {
    private val app = RuntimeEnvironment.getApplication()
    private val activity = Robolectric.buildActivity(MainActivity::class.java)

    /** Said outright: with nothing set, Android's helper answers from the test before. */
    @Before
    fun noAccess() = access(false)

    @After
    fun close() {
        activity.pause().stop().destroy()
        idle()
    }

    @Test
    fun theFirstOpenExplainsTheAccessAndLinksToIt() {
        open()
        assertTrue(shown(R.string.welcome_title))
        click(R.string.access_open)
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, shadowOf(activity.get()).nextStartedActivity.action)
    }

    @Test
    fun theBlockedSwitchStepsLinkToAppInfo() {
        open()
        click(R.string.access_app_info)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(activity.get()).nextStartedActivity.action)
    }

    @Test
    fun itMovesOnOnceAccessIsOn() {
        open()
        assertTrue(shown(R.string.welcome_title))
        activity.pause()
        access(true)
        activity.resume()
        idle()
        assertFalse(shown(R.string.welcome_title))
        assertTrue(shown(R.string.status_nothing_playing))
    }

    @Test
    fun notNowLeavesItAndKeepsTheReminder() {
        open()
        click(R.string.welcome_later)
        assertFalse(shown(R.string.welcome_title))
        assertTrue(shown(R.string.access_title))
    }

    @Test
    fun withAccessItNeverShows() {
        access(true)
        open()
        assertFalse(shown(R.string.welcome_title))
        assertTrue(shown(R.string.status_nothing_playing))
    }

    private fun open() {
        activity.setup()
        idle()
    }

    private fun access(on: Boolean) {
        val listener = ComponentName(app, MediaSessionListenerService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", if (on) listener else "")
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

    private fun nodes(): List<SemanticsNode> {
        fun views(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { views(g.getChildAt(it)) } }.orEmpty())
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return views(activity.get().window.decorView).filterIsInstance<RootForTest>().flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }
    }

    private fun find(text: Int) = nodes().firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == app.getString(text) } == true }

    private fun shown(text: Int) = find(text) != null

    private fun click(text: Int) {
        val node = generateSequence(requireNotNull(find(text)) { "not on screen: ${app.getString(text)}" }) { it.parent }.first { SemanticsActions.OnClick in it.config }
        node.config[SemanticsActions.OnClick].action!!.invoke()
        idle()
    }
}
