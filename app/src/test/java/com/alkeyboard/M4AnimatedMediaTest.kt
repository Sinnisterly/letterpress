package com.alkeyboard

import com.alkeyboard.data.BackgroundCrop
import com.alkeyboard.data.BackgroundStore
import java.io.File
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class M4AnimatedMediaTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun animatedGifKeepsSourceAndCropInsteadOfFlattening() = runBlocking {
        // Two small, differently colored frames.
        val raw = Base64.getDecoder().decode("R0lGODlhCAAGAIEAAP8AAAAAAAAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQADAAAACwAAAAACAAGAAAIDgABCBxIsKDBgwgTDgwIACH5BAEMAAEALAAAAAAIAAYAgQAA/wAAAAAAAAAAAAgOAAEIHEiwoMGDCBMODAgAOw==")
        val store = BackgroundStore(tmp.root)
        val staged = store.stageSource { raw.inputStream() }
        val decoded = decodeTestBackground(staged)
        assertTrue(decoded.animated)
        val buffered = decodeBufferedBackground(staged)
        try { assertTrue(buffered.animated) } finally { buffered.bitmap.recycle() }
        val crop = BackgroundCrop(.25f, 0f, .75f, 1f)
        val saved = store.save(decoded.bitmap, staged, crop, true)
        staged.delete()
        val media = store.media(saved)!!
        assertTrue(media.animated)
        assertEquals(crop, media.crop)
        assertArrayEquals(raw, media.source.readBytes())
        assertNotNull(store.load(saved, 8))
        store.delete(saved)
        assertFalse(media.source.exists())
    }

    @Test fun animatedWebpIsRecognized() {
        val raw = Base64.getDecoder().decode("UklGRsQAAABXRUJQVlA4WAoAAAACAAAABwAABQAAQU5JTQYAAAAAAAAAAABBTk1GSgAAAAAAAAAAAAcAAAUAAHgAAAJWUDggMgAAADABAJ0BKggABgABQCYloAADcAD+8ut///mwP/bz/wR6Af//0uD//pcH//S4P/SkAAAAQU5NRkYAAAAAAAAAAAAHAAAFAAB4AAAAVlA4IC4AAAA0AQCdASoIAAYAAAAmJaAAA3AA/vtV4///S4P/+lwf/9Lg/9Lg//rV5Vesq6AA")
        val file = File(tmp.root, "motion.webp").apply { writeBytes(raw) }
        assertTrue(decodeTestBackground(file).animated)
        val buffered = decodeBufferedBackground(file)
        try { assertTrue(buffered.animated) } finally { buffered.bitmap.recycle() }
    }
}
