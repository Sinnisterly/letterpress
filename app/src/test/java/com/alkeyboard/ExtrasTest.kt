package com.alkeyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.alkeyboard.data.ClipCipher
import com.alkeyboard.data.EmojiTheme
import com.alkeyboard.data.HapticLevel
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.OneHanded
import com.alkeyboard.data.SettingsRepository
import com.alkeyboard.data.TextEffect
import com.alkeyboard.data.decodeClips
import com.alkeyboard.data.encodeClips
import com.alkeyboard.ime.ClipList
import com.alkeyboard.ime.EditAction
import com.alkeyboard.ime.EditorBridge
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.TypingPolicy
import com.alkeyboard.ui.fonts.isDaFontHost
import com.alkeyboard.ui.keyboard.backgroundMatrix
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A one-line text field that also records the extra operations the toolbar uses. */
private class FakeField(var text: String = "", var selected: String = "") : EditorBridge {
    val actions = mutableListOf<EditAction>()
    override fun commit(text: String) { this.text += text }
    override fun deleteBackward() { text = text.dropLast(1) }
    override fun deleteWordBackward() = Unit
    override fun moveCursor(steps: Int) = Unit
    override fun enter() = Unit
    override fun textBeforeCursor(max: Int) = text.takeLast(max)
    override fun replaceBefore(count: Int, text: String) { this.text = this.text.dropLast(count) + text }
    override fun selectedText() = selected
    override fun fieldText() = text
    override fun replaceField(text: String) { this.text = text }
    override fun editAction(action: EditAction) { actions += action }
}

private fun apply(m: FloatArray, r: Int, g: Int, b: Int): Triple<Int, Int, Int> {
    fun row(i: Int) = (m[i * 5] * r + m[i * 5 + 1] * g + m[i * 5 + 2] * b + m[i * 5 + 4]).toInt().coerceIn(0, 255)
    return Triple(row(0), row(1), row(2))
}

@RunWith(RobolectricTestRunner::class)
class ExtrasTest {
    private val cipher = testClipCipher()
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun untouchedBackgroundHasNoColorFilter() {
        assertNull(backgroundMatrix(KeyboardSettings()))
        assertEquals(0, KeyboardSettings().backgroundEffectCount)
    }

    @Test
    fun zeroSaturationGivesGray() {
        val m = backgroundMatrix(KeyboardSettings(saturation = 0f))!!
        val (r, g, b) = apply(m, 200, 40, 90)
        assertTrue("r=$r g=$g b=$b", r == g && g == b)
    }

    @Test
    fun invertFlipsEveryChannel() {
        val m = backgroundMatrix(KeyboardSettings(invert = true))!!
        assertEquals(Triple(255 - 10, 255 - 100, 255 - 250), apply(m, 10, 100, 250))
    }

    @Test
    fun brightnessLiftsAndFullTintReplacesTowardTheColor() {
        val lift = backgroundMatrix(KeyboardSettings(brightness = 0.2f))!!
        val (r, _, _) = apply(lift, 100, 100, 100)
        assertTrue(r > 100)
        val tint = backgroundMatrix(KeyboardSettings(tintAmount = 1f, tintColor = 0xFFFF0000.toInt()))!!
        val (tr, tg, _) = apply(tint, 100, 100, 100)
        assertTrue(tr > tg)
    }

    @Test
    fun resetPutsEveryEffectBack() {
        val busy = KeyboardSettings(
            dim = 0.4f, blur = 8f, vignette = 0.5f, saturation = 0.2f, sepia = 0.5f, grain = 0.3f, pixelate = 0.2f, invert = true,
        )
        assertEquals(8, busy.backgroundEffectCount)
        assertEquals(0, busy.withoutBackgroundEffects().backgroundEffectCount)
    }

    @Test
    fun clipListKeepsNewestFirstWithoutDuplicates() {
        val l = ClipList(limit = 3)
        listOf("a", "b", "c", "a", "d").forEach(l::add)
        assertEquals(listOf("d", "a", "c"), l.items.value)
        l.add("   ")
        l.add("x".repeat(ClipList.MAX_LENGTH + 1))
        assertEquals(3, l.items.value.size)
        l.remove("a")
        assertEquals(listOf("d", "c"), l.items.value)
        l.clear()
        assertTrue(l.items.value.isEmpty())
    }

    @Test
    fun pinnedClipsRoundTripAndSurviveBadData() {
        val clips = listOf("hello, world", "line one\nline two", "quote \" and \\")
        assertEquals(clips, decodeClips(encodeClips(clips, cipher), cipher))
        assertTrue(decodeClips("not json", cipher).isEmpty())
        assertTrue(decodeClips(null, cipher).isEmpty())
    }

    @Test
    fun pinnedClipsAreEncryptedOnDisk() {
        val secret = "correct horse battery staple"
        val stored = encodeClips(listOf(secret), cipher)
        assertTrue(stored.startsWith(ClipCipher.PREFIX))
        assertTrue(!stored.contains("correct"))
        assertEquals(listOf(secret), decodeClips(stored, cipher))
    }

    @Test
    fun tamperedOrForeignSealedClipsReadAsEmpty() {
        val stored = encodeClips(listOf("secret"), cipher)
        val flipped = stored.dropLast(3) + (if (stored.takeLast(3) == "AAA") "BBB" else "AAA")
        assertTrue(decodeClips(flipped, cipher).isEmpty())
        assertTrue(decodeClips(stored, testClipCipher()).isEmpty())
    }

    @Test
    fun clipsSavedAsPlainJsonByAnOlderVersionStillLoad() {
        assertEquals(listOf("old pin"), decodeClips("[\"old pin\"]", cipher))
    }

    @Test
    fun doubleSpaceTypesAPeriodOnlyAfterAWordAndOnlyQuickly() {
        var now = 1_000L
        val field = FakeField()
        val c = KeyboardController(field, clock = { now })
        c.policy = TypingPolicy(doubleSpacePeriod = true)
        "hi".forEach { c.typePrimary(it.toString()) }
        c.space()
        now += 200
        c.space()
        assertEquals("hi. ", field.text)

        // A slow second space stays a plain space, and so does a space after punctuation.
        now += 3_000
        c.space()
        assertEquals("hi.  ", field.text)
        c.typePrimary("a")
        c.space()
        now += 3_000
        c.space()
        assertEquals("hi.  a  ", field.text)
    }

    @Test
    fun barHeightsAddUpWhetherSeparateOrShared() {
        val both = KeyboardSettings(suggestions = true, toolbar = true, stripHeightDp = 52f)
        assertEquals(52f + KeyboardSettings.TOOL_ROW_DP, both.stripRowsDp, 0.01f)
        assertEquals(52f, both.copy(combineStrips = true).stripRowsDp, 0.01f)
        assertEquals(0f, both.copy(suggestions = false, toolbar = false).stripRowsDp, 0.01f)
        assertEquals(KeyboardSettings.TOOL_ROW_DP, both.copy(suggestions = false).stripRowsDp, 0.01f)
    }

    @Test
    fun doubleSpaceIsOffUnlessAsked() {
        val field = FakeField()
        val c = KeyboardController(field, clock = { 0L })
        "hi".forEach { c.typePrimary(it.toString()) }
        c.space()
        c.space()
        assertEquals("hi  ", field.text)
    }

    @Test
    fun translatorReadsTheSelectionFirstThenTheWholeField() {
        val field = FakeField(text = "hello there", selected = "there")
        val c = KeyboardController(field)
        assertEquals("there", c.textToTranslate())
        field.selected = ""
        assertEquals("hello there", c.textToTranslate())
        c.replaceField("hola")
        assertEquals("hola", field.text)
        c.editAction(EditAction.Copy)
        assertEquals(listOf(EditAction.Copy), field.actions)
    }

    @Test
    fun everyNewSettingSurvivesRestart() = runBlocking {
        val file = File(tmp.root, "extras.preferences_pb")
        var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        fun repo() = SettingsRepository(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }), cipher)
        val wanted = KeyboardSettings(
            textEffect = TextEffect.Glow, effectAuto = false, effectColor = 0xFF00E5FF.toInt(), outlineWidth = 3f,
            effectBlur = 9f, effectDistance = 5f, effectAngle = 45f,
            vignette = 0.4f, bottomShade = 0.3f, saturation = 0.5f, brightness = -0.1f, contrast = 1.2f, hue = 120f,
            sepia = 0.2f, tintColor = 0xFFD43B6F.toInt(), tintAmount = 0.3f, invert = true, grain = 0.25f, pixelate = 0.1f,
            toolbar = false, combineStrips = true, toolLabels = com.alkeyboard.data.ToolLabels.Both, stripHeightDp = 52f, toolClipboard = false, toolEdit = false, toolTranslate = true, toolSwitch = false, toolSettings = false,
            translateSource = "fr", translateTarget = "de", translateWifiOnly = false, clipboardHistory = false,
            pinnedClips = listOf("one", "two"),
            numberRow = true, oneHanded = OneHanded.Right, oneHandWidth = 0.7f, keyRadiusDp = 14f, keyFillAlpha = 0.3f,
            spaceLabel = "Letterpress", subTextScale = 1.2f, spaceLabelScale = 0.9f, vignetteSize = 0.3f, doubleSpacePeriod = false, keySound = true, soundVolume = 0.8f,
            hapticLevel = HapticLevel.Strong, emojiTheme = EmojiTheme.Dark,
        )
        repo().update { wanted }
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val back = repo().settings.first()
        scope.cancel()
        assertEquals(wanted, back)
        assertNotNull(back)
    }

    @Test
    fun passwordFieldsAreNeverReadForTranslation() {
        val field = FakeField(text = "hunter2", selected = "hunter2")
        val c = KeyboardController(field)
        c.policy = TypingPolicy(sensitive = true)
        assertEquals("", c.textToTranslate())
        assertEquals("", c.selectedText())
    }

    @Test
    fun onlyRealDaFontHostsAreTrusted() {
        assertTrue(isDaFontHost("dafont.com"))
        assertTrue(isDaFontHost("dl.dafont.com"))
        assertEquals(false, isDaFontHost("evildafont.com"))
        assertEquals(false, isDaFontHost("dafont.com.evil.example"))
        assertEquals(false, isDaFontHost(null))
    }
}
