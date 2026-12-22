package com.alkeyboard

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.alkeyboard.ui.settings.AlTheme
import com.alkeyboard.ui.settings.SettingsScreen
import com.alkeyboard.ui.settings.SettingsViewModel
import android.app.Application
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.ToolLabels
import com.alkeyboard.ime.InputConnectionEditor
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ui.keyboard.KeyboardView
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class M4UiTest {
    @get:Rule val rule = createComposeRule()
    @Test fun keyboardKeysHaveSemanticClickActions() {
        val ic = RecordingInputConnection(ApplicationProvider.getApplicationContext())
        val controller = KeyboardController(InputConnectionEditor({ ic }))
        rule.setContent { KeyboardView(controller, KeyboardSettings(haptics = false), FontFamily.Default, null, applyNavigationInsets = false) }
        rule.onNodeWithTag("key-q").performClick()
        assertEquals("q", ic.text)
    }
    @Test fun narrowToolbarShowsOverflowAndAllActionsRemainReachable() {
        val ic = RecordingInputConnection(ApplicationProvider.getApplicationContext())
        val controller = KeyboardController(InputConnectionEditor({ ic }))
        rule.setContent { Box(Modifier.width(168.dp)) { KeyboardView(controller,
            KeyboardSettings(haptics = false, toolTranslate = true, toolLabels = ToolLabels.Both),
            FontFamily.Default, null, applyNavigationInsets = false) } }
        rule.onNodeWithTag("tool-overflow").assertExists().performClick()
        rule.onNodeWithTag("tool-overflow-paste").assertExists()
    }
    @Test fun studioHomeOpensTheDedicatedAppearanceEditor() {
        val vm = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>())
        rule.setContent { AlTheme { SettingsScreen(vm, {}, {}, {}, {}) } }
        rule.waitUntil(10_000) { vm.settings.value != null }
        rule.onNodeWithTag("studio-appearance").performScrollTo().performClick()
        rule.onNodeWithText("Appearance", substring = false).assertExists()
        rule.onNodeWithText("Expand").assertExists()
        rule.onNodeWithText("Reset section").assertExists()
        rule.onNodeWithText("Done").performClick()
        rule.onNodeWithTag("studio-appearance").assertExists()
    }

    @Test fun highFontScaleInNarrowKeyboardKeepsKeysAndOverflowReachable() {
        val ic = RecordingInputConnection(ApplicationProvider.getApplicationContext())
        val controller = KeyboardController(InputConnectionEditor({ ic }))
        rule.setContent {
            val currentDensity = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(currentDensity, fontScale = 2f)) {
                Box(Modifier.width(180.dp)) {
                    KeyboardView(controller, KeyboardSettings(haptics = false, fontScale = 1.4f, toolTranslate = true, toolLabels = ToolLabels.Both),
                        FontFamily.Default, null, applyNavigationInsets = false)
                }
            }
        }
        val key = rule.onNodeWithTag("key-q")
        val bounds = key.fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(bounds.width > 0f && bounds.height > 0f)
        key.performClick()
        assertEquals("q", ic.text)
        rule.onNodeWithTag("key-enter").assertExists()
        rule.onNodeWithTag("tool-overflow").performClick()
        rule.onNodeWithTag("tool-overflow-paste").assertExists()
    }

}
