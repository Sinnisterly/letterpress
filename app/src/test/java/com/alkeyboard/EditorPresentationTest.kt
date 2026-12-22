package com.alkeyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.alkeyboard.ime.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EditorPresentationTest {
    private fun info(type: Int, action: Int = EditorInfo.IME_ACTION_NONE) = EditorInfo().apply {
        inputType = type
        imeOptions = action
    }

    @Test
    fun numericFieldsUseOnlyTheirRequestedKeys() {
        val pin = editorPresentation(info(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertEquals(FieldLayout.Pin, pin.layout)
        assertEquals(Layer.Pad, pin.homeLayer)
        assertTrue(pin.layout.extraKeys.isEmpty())
        val decimal = editorPresentation(info(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL))
        assertEquals(listOf(".", ","), decimal.layout.extraKeys)
        val both = editorPresentation(info(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED or InputType.TYPE_NUMBER_FLAG_DECIMAL))
        assertTrue(both.layout.extraKeys.containsAll(listOf("+", "-", ".", ",")))
    }

    @Test
    fun phoneDateAndTimeHaveDistinctLayouts() {
        assertEquals(FieldLayout.Phone, editorPresentation(info(InputType.TYPE_CLASS_PHONE)).layout)
        assertEquals(FieldLayout.Date, editorPresentation(info(InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE)).layout)
        assertEquals(FieldLayout.Time, editorPresentation(info(InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME)).layout)
    }

    @Test
    fun emailAndUrlKeepLettersWithQuickShortcuts() {
        val email = editorPresentation(info(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertEquals(FieldLayout.Email, email.layout)
        assertEquals(Layer.Letters, email.homeLayer)
        val url = editorPresentation(info(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI))
        assertEquals(FieldLayout.Url, url.layout)
    }

    @Test
    fun enterFollowsRequestedActionAndNoEnterFlag() {
        val search = info(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH)
        assertEquals("Search", editorPresentation(search).enterLabel)
        search.imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_ENTER_ACTION
        assertNull(editorPresentation(search).enterLabel)
        val custom = info(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_DONE).apply {
            actionLabel = "Join"
            actionId = 42
        }
        assertEquals("Join", editorPresentation(custom).enterLabel)
    }
}
