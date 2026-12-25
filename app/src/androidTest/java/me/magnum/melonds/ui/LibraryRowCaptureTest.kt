package me.magnum.melonds.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import me.magnum.melonds.R
import me.magnum.melonds.domain.model.Cheat
import me.magnum.melonds.domain.model.CheatInFolder
import me.magnum.melonds.domain.model.RomIconFiltering
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.model.rom.config.RomConfig
import me.magnum.melonds.ui.cheats.ui.item.CheatInFolderItem
import me.magnum.melonds.ui.common.component.romlist.ConfigurableRomItem
import me.magnum.melonds.ui.romdetails.model.RomConfigUiModel
import me.magnum.melonds.ui.romdetails.model.RomConfigUiState
import me.magnum.melonds.ui.romdetails.ui.RomConfigUi
import me.magnum.melonds.ui.romlist.RomIcon
import me.magnum.melonds.ui.settings.SettingsActivity
import me.magnum.melonds.ui.theme.MelonTheme
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Opt-in component comparison on a dedicated test emulator. No library or cheat DB required. */
@RunWith(AndroidJUnit4::class)
class LibraryRowCaptureTest {
    @Test fun captureRowsAndDetails() {
        val label = InstrumentationRegistry.getArguments().getString("rowCapture")
        assumeTrue(label != null)
        require(label!!.matches(Regex("[a-zA-Z0-9_-]+")))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val out = File(instrumentation.targetContext.filesDir, "row-captures").apply { mkdirs() }
        val rom = Rom("Trail Racing", "Circuit", "Trail_Racing_Championship_Europe_Rev_2.nds",
            Uri.EMPTY, null, RomConfig(customName = "Trail Racing • Winter Cup 2"), null, false, "")
        val icon = createBitmap(32, 32).apply {
            for (x in 0..31) for (y in 0..31) {
                val dark = (x / 8 + y / 8) % 2 == 0
                setPixel(x, y, if (dark) 0xff1d445a.toInt() else 0xff94d8c8.toInt())
            }
        }
        for (page in listOf("rows", "details")) {
            ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        MelonTheme {
                            Surface(Modifier.fillMaxSize()) {
                                Column(Modifier.systemBarsPadding()) {
                                    if (page == "rows") {
                                        ConfigurableRomItem(Modifier.fillMaxWidth(), rom, onClick = {},
                                            onConfigClick = {}, retrieveTitleIcon = { RomIcon(icon, RomIconFiltering.NONE) })
                                        ConfigurableRomItem(Modifier.fillMaxWidth(),
                                            rom.copy(name = "Sky Race", fileName = "Sky Race.nds", config = RomConfig()),
                                            onClick = {}, onConfigClick = {},
                                            retrieveTitleIcon = { RomIcon(icon, RomIconFiltering.NONE) })
                                        Text(stringResource(R.string.cheats), Modifier.padding(16.dp),
                                            style = MaterialTheme.typography.h6)
                                        CheatInFolderItem(Modifier.fillMaxWidth(),
                                            CheatInFolder(Cheat(1, 1, "Unlock the winter championship",
                                                "Press L and R on the track selection screen.", "", false), "Championship tracks"),
                                            onEditClick = {}, onDeleteClick = {}, onClick = {})
                                    } else {
                                        RomConfigUi(Modifier.fillMaxSize(), PaddingValues(), rom,
                                            RomConfigUiState.Ready(RomConfigUiModel(customName = rom.config.customName)), {}, {})
                                    }
                                }
                            }
                        }
                    }
                }
                instrumentation.waitForIdleSync()
                instrumentation.uiAutomation.waitForIdle(500, 5000)
                val screen = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                File(out, "$label-$page.png").outputStream().use {
                    check(screen.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                screen.recycle()
            }
        }
        icon.recycle()
    }
}
