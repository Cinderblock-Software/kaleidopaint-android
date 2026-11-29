// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

enum class EditorAction(val reportName: String) {
    UNDO("undo"),
    REDO("redo"),
    DRAW("draw"),
    EDIT("edit"),
    LOCK("lock"),
    GUIDES("guides"),
    COLORS("colors"),
    REALIGN("realign"),
    SHAPE("shape"),
    ABOUT("about"),
}

enum class FileAction {
    LIBRARY,
    RENAME,
    OPEN,
    SAVE,
}

enum class ColorTarget {
    BRUSH,
    FILL,
    BACKGROUND,
}

enum class EditorDialog {
    SHAPE
}

internal enum class ChromePanel(val colorTarget: ColorTarget? = null) {
    BRUSH(ColorTarget.BRUSH),
    FILL(ColorTarget.FILL),
    BACKGROUND(ColorTarget.BACKGROUND),
    WIDTH,
    SMOOTHING,
    SYMMETRY,
    EXPORT,
    HELP,
    QUICK_START,
    EDITOR_HELP,
    TUTORIALS,
    GALLERY,
    CONTACT,
    TRANSLATORS,
}
