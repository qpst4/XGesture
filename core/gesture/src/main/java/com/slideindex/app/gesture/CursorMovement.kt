package com.slideindex.app.gesture

/** Stable names are persisted in action payloads; do not rename existing entries. */
enum class CursorMovement {
    PREVIOUS_CHARACTER, NEXT_CHARACTER, PREVIOUS_WORD, NEXT_WORD,
    PREVIOUS_LINE, NEXT_LINE, PARAGRAPH_START, PARAGRAPH_END, TEXT_START, TEXT_END,
}
