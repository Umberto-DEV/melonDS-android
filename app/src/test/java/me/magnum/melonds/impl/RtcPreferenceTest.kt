package me.magnum.melonds.impl

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreference
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import me.magnum.melonds.R
import me.magnum.melonds.common.uridelegates.UriHandler
import me.magnum.melonds.impl.input.ControllerConfigurationFactory
import me.magnum.melonds.ui.settings.fragments.SystemPreferencesFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
class RtcPreferenceTest {
    private lateinit var preferences: SharedPreferences
    private lateinit var settings: SharedPreferencesSettingsRepository

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        preferences = PreferenceManager.getDefaultSharedPreferences(context)
        preferences.edit().clear().commit()
        settings = SharedPreferencesSettingsRepository(
            context, preferences, unused<ControllerConfigurationFactory>(), Json, unused<UriHandler>(),
            CoroutineScope(SupervisorJob().apply { cancel() }),
        )
    }

    @Test fun upstreamResumeSettingAppliesOnlyWhenTheLocalChoiceIsMissing() {
        assertFalse(settings.isRtcSyncToHostEnabled())
        preferences.edit().putBoolean("sync_rtc_on_resume", true).commit()
        assertTrue(settings.isRtcSyncToHostEnabled())
        assertFalse(preferences.contains("rtc_sync_to_host"))

        preferences.edit().putBoolean("rtc_sync_to_host", false).commit()
        assertFalse(settings.isRtcSyncToHostEnabled())
        assertTrue(preferences.getBoolean("sync_rtc_on_resume", false))

        preferences.edit().remove("rtc_sync_to_host").putBoolean("sync_rtc_on_resume", false).commit()
        assertFalse(settings.isRtcSyncToHostEnabled())
        preferences.edit().putBoolean("rtc_sync_to_host", true).commit()
        val beforeRead = preferences.all
        assertTrue(settings.isRtcSyncToHostEnabled())
        assertEquals(beforeRead, preferences.all)
    }

    @Test fun openingSystemSettingsKeepsTheUpstreamChoiceUntilTheUserTogglesIt() {
        preferences.edit().putBoolean("sync_rtc_on_resume", true).commit()
        val controller = Robolectric.buildActivity(FragmentActivity::class.java)
        controller.get().setTheme(R.style.AppTheme)
        controller.setup()
        try {
            val manager = controller.get().supportFragmentManager
            fun openSwitch(): SwitchPreference {
                val fragment = SystemPreferencesFragment()
                // Skip native application startup and inject only the dependency used by this screen.
                ReflectionHelpers.setField(fragment, "injected", true)
                ReflectionHelpers.setField(fragment, "componentContext", controller.get())
                fragment.settingsRepository = settings
                manager.beginTransaction().replace(android.R.id.content, fragment).commitNow()
                return requireNotNull(fragment.findPreference<SwitchPreference>("rtc_sync_to_host"))
            }

            val rtc = openSwitch()
            assertTrue(rtc.isChecked)
            assertTrue(settings.isRtcSyncToHostEnabled())
            assertFalse(preferences.contains("rtc_sync_to_host"))

            rtc.isChecked = false
            assertFalse(settings.isRtcSyncToHostEnabled())
            assertFalse(openSwitch().isChecked)
            assertTrue(preferences.getBoolean("sync_rtc_on_resume", false))
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private inline fun <reified T> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            error("Unexpected dependency call: ${method.name}")
        } as T
}
