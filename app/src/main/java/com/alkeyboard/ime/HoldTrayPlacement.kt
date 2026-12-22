package com.alkeyboard.ime

/** Horizontal tray coordinates in root space. The default choice stays under the held key, even at the edges. */
internal data class HoldTrayPlacement(
    val left: Float,
    val cellWidth: Float,
    val order: List<Int>,
) {
    val width: Float get() = cellWidth * order.size

    fun choiceAt(rootX: Float): Int? {
        if (rootX < left || rootX > left + width || cellWidth <= 0f) return null
        return order[((rootX - left) / cellWidth).toInt().coerceIn(0, order.lastIndex)]
    }

    companion object {
        fun create(keyLeft: Float, keyRight: Float, screenWidth: Float, choices: Int, preferredCell: Float): HoldTrayPlacement {
            val count = choices.coerceAtLeast(1)
            val available = screenWidth.coerceAtLeast(1f)
            val cell = preferredCell.coerceAtLeast(1f).coerceAtMost(available / count)
            val center = (keyLeft + keyRight) / 2
            val left = (center - cell / 2).coerceIn(0f, (available - cell * count).coerceAtLeast(0f))
            val anchor = ((center - left) / cell).toInt().coerceIn(0, count - 1)
            val order = (1 until count).toMutableList().apply { add(anchor, 0) }
            return HoldTrayPlacement(left, cell, order)
        }
    }
}
