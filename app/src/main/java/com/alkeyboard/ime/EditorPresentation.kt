package com.alkeyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo

enum class FieldLayout(val extraKeys: List<String> = emptyList()) {
    Text, Email, Url,
    Number, Pin, Decimal(listOf(".", ",")), Signed(listOf("-", "+")),
    SignedDecimal(listOf("-", "+", ".", ",")),
    Phone(listOf("+", "*", "#", ",")), Date(listOf("/", "-", ".")),
    Time(listOf(":")), DateTime(listOf("/", "-", ":", ".")),
    ;

    val isPad: Boolean get() = this != Text && this != Email && this != Url
}

data class EditorPresentation(
    val layout: FieldLayout = FieldLayout.Text,
    val enterLabel: String? = null,
) {
    val homeLayer: Layer get() = if (layout.isPad) Layer.Pad else Layer.Letters
}

/** The keyboard presents the keys and action requested by the focused editor. */
fun editorPresentation(info: EditorInfo?): EditorPresentation {
    val type = info?.inputType ?: 0
    val variation = type and InputType.TYPE_MASK_VARIATION
    val layout = when (type and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_NUMBER -> when {
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD -> FieldLayout.Pin
            type and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0 && type and InputType.TYPE_NUMBER_FLAG_SIGNED != 0 -> FieldLayout.SignedDecimal
            type and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0 -> FieldLayout.Decimal
            type and InputType.TYPE_NUMBER_FLAG_SIGNED != 0 -> FieldLayout.Signed
            else -> FieldLayout.Number
        }
        InputType.TYPE_CLASS_PHONE -> FieldLayout.Phone
        InputType.TYPE_CLASS_DATETIME -> when (variation) {
            InputType.TYPE_DATETIME_VARIATION_DATE -> FieldLayout.Date
            InputType.TYPE_DATETIME_VARIATION_TIME -> FieldLayout.Time
            else -> FieldLayout.DateTime
        }
        InputType.TYPE_CLASS_TEXT -> when (variation) {
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> FieldLayout.Email
            InputType.TYPE_TEXT_VARIATION_URI -> FieldLayout.Url
            else -> FieldLayout.Text
        }
        else -> FieldLayout.Text
    }
    val action = effectiveEnterAction(info)
    val customLabel = info?.actionLabel?.toString()?.takeIf { it.isNotBlank() && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED }
    val label = customLabel?.take(16) ?: when (action) {
        EditorInfo.IME_ACTION_GO -> "Go"
        EditorInfo.IME_ACTION_SEARCH -> "Search"
        EditorInfo.IME_ACTION_SEND -> "Send"
        EditorInfo.IME_ACTION_NEXT -> "Next"
        EditorInfo.IME_ACTION_PREVIOUS -> "Previous"
        EditorInfo.IME_ACTION_DONE -> "Done"
        else -> null
    }
    return EditorPresentation(layout, label)
}
