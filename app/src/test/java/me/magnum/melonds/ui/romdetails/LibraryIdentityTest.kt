package me.magnum.melonds.ui.romdetails

import android.net.Uri
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import me.magnum.melonds.domain.model.RomIconFiltering
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.model.rom.config.RomConfig
import me.magnum.melonds.ui.common.component.romlist.ConfigurableRomItem
import me.magnum.melonds.ui.romdetails.model.RomConfigUiModel
import me.magnum.melonds.ui.romdetails.model.RomConfigUiState
import me.magnum.melonds.ui.romdetails.ui.RomConfigUi
import me.magnum.melonds.ui.romlist.RomIcon
import me.magnum.melonds.ui.theme.MelonTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w320dp-h640dp", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibraryIdentityTest {
    @get:Rule val compose = createComposeRule()
    private val custom = "Trail Racing • Winter Cup 2"
    private val rom = Rom("Trail Racing", "Circuit", "Trail_Racing_Championship_Europe_Rev_2.nds",
        Uri.EMPTY, null, RomConfig(customName = custom), null, false, "")

    private fun layout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    @Test fun customNameCanWrapAndTheTwoActionsRemainSeparate() {
        var opens = 0
        var edits = 0
        compose.setContent {
            MelonTheme {
                ConfigurableRomItem(Modifier.fillMaxWidth(), rom, onClick = { opens++ },
                    onConfigClick = { edits++ }, retrieveTitleIcon = { RomIcon(null, RomIconFiltering.NONE) })
            }
        }
        val title = layout(custom)
        assertEquals(2, title.lineCount)
        assertFalse(title.hasVisualOverflow)
        assertEquals(1, layout(rom.fileName).lineCount)
        compose.onNodeWithText(custom).assertHeightIsAtLeast(48.dp).performClick()
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)[1].performClick()
        assertEquals(1, opens)
        assertEquals(1, edits)
    }

    @Test fun fullFilenameIsReadableInConfigurationWithoutRenaming() {
        compose.setContent {
            MelonTheme {
                RomConfigUi(Modifier.fillMaxSize(), PaddingValues(), rom,
                    RomConfigUiState.Ready(RomConfigUiModel(customName = custom)), { error("Unexpected edit") }, {})
            }
        }
        assertFalse(layout(rom.fileName).hasVisualOverflow)
        compose.onNodeWithText(custom).assertHasClickAction()
    }
}
