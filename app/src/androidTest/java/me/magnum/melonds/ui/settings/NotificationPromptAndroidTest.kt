package me.magnum.melonds.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.appcompat.app.AlertDialog
import androidx.preference.Preference
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import me.magnum.melonds.MelonDSApplication
import me.magnum.melonds.R
import me.magnum.melonds.common.workers.CheatImportWorker
import me.magnum.melonds.ui.settings.fragments.CheatsPreferencesFragment
import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Run on a fresh disposable guest before the real worker notification test grants access. */
@RunWith(AndroidJUnit4::class)
class NotificationPromptAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ApplicationProvider.getApplicationContext<MelonDSApplication>()

    @Test(timeout = 35000)
    fun onlyBackgroundRequestsAccessAndDenialLeavesTheImportEnqueued() {
        assumeTrue(Build.VERSION.SDK_INT >= 33 &&
            InstrumentationRegistry.getArguments().getString("dedicatedPromptAvd") == "true")
        assertTrue(app.packageName.endsWith(".dev"))
        val permission = Manifest.permission.POST_NOTIFICATIONS
        assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission(permission))
        val manager = WorkManager.getInstance(app)
        // Keep the production observer in STARTING. No source URI, import or fixture data needed.
        val request = OneTimeWorkRequestBuilder<CheatImportWorker>()
            .setInitialDelay(1, TimeUnit.HOURS).build()
        manager.enqueueUniqueWork("cheat_import_worker", ExistingWorkPolicy.KEEP, request)
            .result.get(5, TimeUnit.SECONDS)
        fun enqueued() = manager.getWorkInfoById(request.id).get(5, TimeUnit.SECONDS)?.state == WorkInfo.State.ENQUEUED
        try {
            assertTrue(enqueued())
            ActivityScenario.launch(SettingsActivity::class.java).use { activity ->
                val settings = CheatsPreferencesFragment()
                activity.onActivity {
                    it.supportFragmentManager.beginTransaction().replace(R.id.settings_container, settings).commitNow()
                    val pref = requireNotNull(settings.findPreference<Preference>("cheats_import"))
                    assertTrue(requireNotNull(pref.onPreferenceClickListener).onPreferenceClick(pref))
                }
                val ui = instrumentation.uiAutomation
                // An idle event queue can precede the next active window during a dialog transition.
                fun awaitWindow(matches: (String) -> Boolean): AccessibilityNodeInfo {
                    val deadline = SystemClock.uptimeMillis() + 6000
                    do {
                        val root = ui.rootInActiveWindow
                        if (root != null && matches(root.packageName.toString())) return root
                        SystemClock.sleep(50)
                    } while (SystemClock.uptimeMillis() < deadline)
                    throw AssertionError("Unexpected active window: ${ui.rootInActiveWindow?.packageName}")
                }
                fun capture(name: String) {
                    val screen = requireNotNull(ui.takeScreenshot())
                    try {
                        File(app.cacheDir, "$name.png").outputStream().use {
                            check(screen.compress(Bitmap.CompressFormat.PNG, 100, it))
                        }
                    } finally {
                        screen.recycle()
                    }
                }
                ui.waitForIdle(500, 5000)
                capture("import-open")
                assertEquals(app.packageName, ui.rootInActiveWindow?.packageName?.toString())
                activity.onActivity {
                    val dialog = settings.childFragmentManager.fragments.filterIsInstance<CheatsImportProgressDialog>().single()
                    val alert = dialog.requireDialog() as AlertDialog
                    assertTrue(alert.isShowing)
                    assertTrue(alert.getButton(AlertDialog.BUTTON_POSITIVE).performClick())
                }
                ui.waitForIdle(500, 5000)
                // Google and AOSP images can use different package names for the
                // controller process and its resources. Match the ID in this window only.
                fun denyButtons(node: AccessibilityNodeInfo): List<AccessibilityNodeInfo> = buildList {
                    if (node.viewIdResourceName?.endsWith(":id/permission_deny_button") == true) add(node)
                    for (i in 0 until node.childCount) node.getChild(i)?.let { addAll(denyButtons(it)) }
                }
                fun awaitDenialButton(): AccessibilityNodeInfo {
                    val deadline = SystemClock.uptimeMillis() + 7000
                    do {
                        val root = ui.rootInActiveWindow
                        if (root?.packageName?.toString()?.endsWith(".permissioncontroller") == true) {
                            denyButtons(root).singleOrNull()?.let { if (it.isVisibleToUser && it.isEnabled) return it }
                        }
                        SystemClock.sleep(50)
                    } while (SystemClock.uptimeMillis() < deadline)
                    throw AssertionError("Notification denial button never became visible")
                }
                val deny = awaitDenialButton()
                ui.waitForIdle(300, 3000)
                capture("import-background")
                assertTrue(deny.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                ui.waitForIdle(500, 5000)
                awaitWindow { it == app.packageName }
                assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission(permission))
                assertTrue(enqueued())
            }
        } finally {
            manager.cancelWorkById(request.id).result.get(5, TimeUnit.SECONDS)
        }
    }
}
