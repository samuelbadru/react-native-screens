package com.swmansion.rnscreens.core.containers.tabs.appearance

import android.graphics.Rect

/** The padding between the start icon gravity's pill and its content, start and end unresolved. */
internal data class TabsExpandedPaddingPx(
    val startPx: Int,
    val topPx: Int,
    val endPx: Int,
    val bottomPx: Int,
) {
    // A new Rect per call: the item view keeps the reference it is given. The sides match an LTR item;
    // TabsAppearanceApplicator.applyExpandedPadding replaces the margins Material copies from them.
    fun toRect() = Rect(startPx, topPx, endPx, bottomPx)
}
