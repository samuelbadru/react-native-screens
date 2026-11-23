package com.swmansion.rnscreens.core.containers.tabs.appearance

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import com.google.android.material.R
import com.google.android.material.badge.BadgeDrawable
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.navigation.NavigationBarItemView
import com.google.android.material.navigation.NavigationBarView
import com.swmansion.rnscreens.core.common.text.FontResolver
import com.swmansion.rnscreens.core.common.text.TextAppearanceDefaults
import com.swmansion.rnscreens.core.containers.tabs.container.TabsMenuItemState
import com.swmansion.rnscreens.core.containers.tabs.item.TabsContainerItem
import com.swmansion.rnscreens.core.utils.dpToPx
import com.swmansion.rnscreens.core.utils.pxToDp
import com.swmansion.rnscreens.core.utils.spToPx
import kotlin.math.roundToInt

internal class TabsAppearanceApplicator(
    private val bottomNavigationView: BottomNavigationView,
    private val titleFontResolver: FontResolver,
) {
    internal fun defaultIconSizeDp(defaults: TabsAppearanceDefaults): Float = bottomNavigationView.pxToDp(defaults.iconSizePx)

    internal fun effectiveIconSizeDp(
        item: TabsContainerItem,
        defaults: TabsAppearanceDefaults,
    ): Float = item.appearance?.tabBarItemIconSize?.takeIf { it > 0f } ?: defaultIconSizeDp(defaults)

    // Rounds like Material's getDimensionPixelSize, so the default icon box matches the one Material
    // sizes from the style.
    private fun dpToPxRounded(dp: Float): Int = bottomNavigationView.dpToPx(dp).roundToInt()

    @get:SuppressLint("RestrictedApi")
    private val itemViews: Sequence<NavigationBarItemView>
        get() = bottomNavigationView.menuViewGroup.children.filterIsInstance<NavigationBarItemView>()

    // Material allows only one icon size for all items; iconBoxDp is the largest effective per-tab size.
    internal fun applyIconBox(iconBoxDp: Float) {
        val iconBoxPx = dpToPxRounded(iconBoxDp)
        if (bottomNavigationView.itemIconSize != iconBoxPx) {
            bottomNavigationView.itemIconSize = iconBoxPx
        }
    }

    /**
     * The setters forward to every item view and re-lay it out. Only the changed ones run: Material's
     * setLabelMaxLines has no equality check and discards the text layout of every label, and the
     * padding setters re-run setChecked on every item.
     */
    @SuppressLint("RestrictedApi")
    internal fun applyItemSpacing(
        overrides: TabsItemSpacingOverrides,
        defaults: TabsAppearanceDefaults,
    ) {
        val spacing = TabsItemSpacing.resolve(overrides, defaults, ::dpToPxRounded)
        val applied = TabsItemSpacing.current(bottomNavigationView)
        if (spacing == applied) {
            return
        }
        if (spacing.itemPaddingTopPx != applied.itemPaddingTopPx) {
            bottomNavigationView.itemPaddingTop = spacing.itemPaddingTopPx
        }
        if (spacing.itemPaddingBottomPx != applied.itemPaddingBottomPx) {
            bottomNavigationView.itemPaddingBottom = spacing.itemPaddingBottomPx
        }
        if (spacing.iconLabelHorizontalSpacingPx != applied.iconLabelHorizontalSpacingPx) {
            bottomNavigationView.iconLabelHorizontalSpacing = spacing.iconLabelHorizontalSpacingPx
        }
        if (spacing.activeIndicatorLabelPaddingPx != applied.activeIndicatorLabelPaddingPx) {
            bottomNavigationView.activeIndicatorLabelPadding = spacing.activeIndicatorLabelPaddingPx
            // NavigationBarItemView's setter writes the margin of the label below the icon and requests at
            // most a layout of the item view, which does not re-measure the label's container (Material 1.14.0).
            for (itemView in itemViews) {
                itemView.labelGroup.requestLayout()
            }
        }
        if (spacing.labelMaxLines != applied.labelMaxLines) {
            bottomNavigationView.setLabelMaxLines(spacing.labelMaxLines)
        }
    }

    /**
     * @return whether the bar's layout changed. The setters update every item view in place:
     * NavigationBarMenuView.updateMenuView rebuilds item views only when the menu structure differs
     * and starts a transition only when the selected item changed.
     */
    internal fun applyItemLayout(layout: TabsItemLayout): Boolean {
        val appliedLayout = TabsItemLayout.current(bottomNavigationView)
        if (layout == appliedLayout) {
            return false
        }
        bottomNavigationView.itemIconGravity = layout.iconGravity.materialValue
        bottomNavigationView.itemGravity = layout.itemGravity.materialValue
        if (layout.iconGravity != appliedLayout.iconGravity) {
            applyBadgeFixedEdge(layout.iconGravity)
        }
        return true
    }

    // Material passes the fixed edge to a badge only in NavigationBarItemView.setBadge, as it expects
    // the activity to be recreated on a configuration change. Without this, an existing badge keeps
    // the edge of the previous icon gravity and lands off the icon. The mapping is the one of
    // NavigationBarItemView.updateItemIconGravity (Material 1.14.0); the badge re-anchors when the
    // item lays out.
    private fun applyBadgeFixedEdge(iconGravity: TabsItemIconGravity) {
        val fixedEdge =
            when (iconGravity) {
                TabsItemIconGravity.TOP -> BadgeDrawable.BADGE_FIXED_EDGE_START
                TabsItemIconGravity.START -> BadgeDrawable.BADGE_FIXED_EDGE_END
            }
        val menu = bottomNavigationView.menu
        for (index in 0 until menu.size()) {
            bottomNavigationView.getBadge(menu.getItem(index).itemId)?.setBadgeFixedEdge(fixedEdge)
        }
    }

    // The spacing between icon and label in the start icon gravity. Without this, an item built in that
    // gravity on an RTL bar has it on the other side of the label: NavigationBarItemView
    // .setExpandedLabelGroupMargins (Material 1.14.0) reads LTR then, see setRelativeMargins.
    @SuppressLint("RestrictedApi")
    internal fun applyIconLabelMargins() {
        // As in setExpandedLabelGroupMargins: no spacing without an icon.
        val spacingPx = if (bottomNavigationView.itemIconSize > 0) bottomNavigationView.iconLabelHorizontalSpacing else 0
        for (itemView in itemViews) {
            itemView.expandedLabelGroup.setRelativeMargins(spacingPx, 0)
        }
    }

    // Material writes these margins as left and right, and not again when the direction resolves; a new or
    // re-added view reads as LTR until then (its first measure, or an ancestor's setLayoutDirection). Relative
    // margins follow the direction. The resolved pair, the only one Material overwrites, is the params' one.
    // No-op without params: the expanded label group gets them on the first switch to the start gravity.
    private fun View.setRelativeMargins(
        startPx: Int,
        endPx: Int,
    ) {
        val params = layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val isRtl = params.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val isApplied =
            params.isMarginRelative &&
                params.marginStart == startPx &&
                params.marginEnd == endPx &&
                params.leftMargin == (if (isRtl) endPx else startPx) &&
                params.rightMargin == (if (isRtl) startPx else endPx)
        if (isApplied) {
            return
        }
        params.marginStart = startPx
        params.marginEnd = endPx
        layoutParams = params
    }

    // Auto-scale preserves the themed default padding around the icon: default indicator minus default icon size.
    private fun autoIndicatorHorizontalPaddingDp(defaults: TabsAppearanceDefaults): Float =
        bottomNavigationView.pxToDp(defaults.activeIndicatorWidthPx.toFloat()) - defaultIconSizeDp(defaults)

    private fun autoIndicatorVerticalPaddingDp(defaults: TabsAppearanceDefaults): Float =
        bottomNavigationView.pxToDp(defaults.activeIndicatorHeightPx.toFloat()) - defaultIconSizeDp(defaults)

    internal fun effectiveIndicatorWidthDp(
        item: TabsContainerItem,
        defaults: TabsAppearanceDefaults,
    ): Float =
        item.appearance?.tabBarItemActiveIndicatorWidth?.takeIf { it > 0f }
            ?: (effectiveIconSizeDp(item, defaults) + autoIndicatorHorizontalPaddingDp(defaults))

    internal fun effectiveIndicatorHeightDp(
        item: TabsContainerItem,
        defaults: TabsAppearanceDefaults,
    ): Float =
        item.appearance?.tabBarItemActiveIndicatorHeight?.takeIf { it > 0f }
            ?: (effectiveIconSizeDp(item, defaults) + autoIndicatorVerticalPaddingDp(defaults))

    // 0 is a valid side: the pill touches the content.
    private fun resolveExpandedPadding(
        item: TabsContainerItem,
        defaults: TabsAppearanceDefaults,
    ): TabsExpandedPaddingPx {
        val appearance = item.appearance
        val style = defaults.activeIndicatorExpandedPadding

        fun side(
            dp: Float?,
            stylePx: Int,
        ): Int = dp?.takeIf { it >= 0f }?.let(::dpToPxRounded) ?: stylePx
        return TabsExpandedPaddingPx(
            startPx = side(appearance?.tabBarItemActiveIndicatorExpandedPaddingStart, style.startPx),
            topPx = side(appearance?.tabBarItemActiveIndicatorExpandedPaddingTop, style.topPx),
            endPx = side(appearance?.tabBarItemActiveIndicatorExpandedPaddingEnd, style.endPx),
            bottomPx = side(appearance?.tabBarItemActiveIndicatorExpandedPaddingBottom, style.bottomPx),
        )
    }

    private fun resolveActiveIndicatorGeometry(
        item: TabsContainerItem,
        defaults: TabsAppearanceDefaults,
        layout: TabsItemLayout,
        iconBoxDp: Float,
    ): TabsActiveIndicatorGeometry {
        val appearance = item.appearance
        val expandedPadding = resolveExpandedPadding(item, defaults)
        return TabsActiveIndicatorGeometry(
            widthPx =
                when (layout.iconGravity) {
                    TabsItemIconGravity.TOP -> dpToPxRounded(effectiveIndicatorWidthDp(item, defaults))
                    // Material takes this width as the minimum of the pill that hugs icon and label, and requests
                    // layout on every pass while the minimum keeps the pill wider than its content. So it is an
                    // icon-only item's content, capped at the style's width. The padding is the one
                    // applyExpandedPadding writes in the same pass.
                    TabsItemIconGravity.START ->
                        minOf(
                            defaults.activeIndicatorWidthPx,
                            dpToPxRounded(iconBoxDp) + expandedPadding.startPx + expandedPadding.endPx,
                        )
                },
            heightPx = dpToPxRounded(effectiveIndicatorHeightDp(item, defaults)),
            expandedWidthPx =
                when (val width = appearance?.tabBarItemActiveIndicatorExpandedWidth) {
                    null -> defaults.activeIndicatorExpandedWidthPx
                    TabsActiveIndicatorExpandedWidth.WrapContent -> NavigationBarView.ACTIVE_INDICATOR_WIDTH_WRAP_CONTENT
                    TabsActiveIndicatorExpandedWidth.MatchParent -> NavigationBarView.ACTIVE_INDICATOR_WIDTH_MATCH_PARENT
                    is TabsActiveIndicatorExpandedWidth.Fixed -> dpToPxRounded(width.dp)
                },
            expandedHeightPx =
                appearance?.tabBarItemActiveIndicatorExpandedHeight?.takeIf { it > 0f }?.let(::dpToPxRounded)
                    ?: defaults.activeIndicatorExpandedHeightPx,
            // 0 is a valid margin: the pill reaches the item's edges.
            expandedMarginHorizontalPx =
                appearance?.tabBarItemActiveIndicatorExpandedMarginHorizontal?.takeIf { it >= 0f }?.let(::dpToPxRounded)
                    ?: defaults.activeIndicatorExpandedMarginHorizontalPx,
            expandedPadding = expandedPadding,
        )
    }

    /**
     * @return `false` when the menu item's view doesn't exist yet, so nothing could be applied.
     */
    @SuppressLint("RestrictedApi")
    internal fun applyActiveIndicatorSize(
        menuItem: MenuItem,
        item: TabsContainerItem,
        state: TabsMenuItemState,
        defaults: TabsAppearanceDefaults,
        layout: TabsItemLayout,
        iconBoxDp: Float,
    ): Boolean {
        // NavigationBarItemView is restricted Material API. Without it, Material only offers one active
        // indicator size for the whole tab bar (BottomNavigationView.itemActiveIndicator*).
        val itemView = itemViews.firstOrNull { it.id == menuItem.itemId } ?: return false
        val geometry = resolveActiveIndicatorGeometry(item, defaults, layout, iconBoxDp)
        // Before the early return: a gravity change rewrites the margins and can leave the geometry equal.
        applyExpandedPadding(itemView, layout, geometry.expandedPadding)
        // A fresh item view holds the style's sizes and padding: NavigationBarView reads them from
        // itemActiveIndicatorStyle and NavigationBarMenuView.createMenuItem pushes them to every new
        // item view, copying the padding into its margins in the start icon gravity. This holds while
        // nothing calls NavigationBarView's bar-wide active indicator size and padding setters.
        val applied = state.appliedActiveIndicator ?: TabsActiveIndicatorGeometry.fromStyle(defaults)
        if (geometry == applied) {
            return true
        }
        // Each setter re-lays the item out and the margin setter also re-pads it, so only the changed ones run.
        if (geometry.widthPx != applied.widthPx) {
            itemView.setActiveIndicatorWidth(geometry.widthPx)
        }
        if (geometry.heightPx != applied.heightPx) {
            itemView.setActiveIndicatorHeight(geometry.heightPx)
        }
        if (geometry.expandedWidthPx != applied.expandedWidthPx) {
            itemView.setActiveIndicatorExpandedWidth(geometry.expandedWidthPx)
            if (geometry.expandedWidthPx == NavigationBarView.ACTIVE_INDICATOR_WIDTH_WRAP_CONTENT &&
                layout.iconGravity == TabsItemIconGravity.START
            ) {
                // Material shrinks a wrap-content pill only from the layout listener on the inner content
                // container, and the setter measures the content container, which includes the pill. A wider
                // pill keeps its width until the inner container is laid out again; the label group is in it.
                itemView.expandedLabelGroup.requestLayout()
            }
        }
        if (geometry.expandedHeightPx != applied.expandedHeightPx) {
            itemView.setActiveIndicatorExpandedHeight(geometry.expandedHeightPx)
        }
        if (geometry.expandedMarginHorizontalPx != applied.expandedMarginHorizontalPx) {
            itemView.setActiveIndicatorExpandedMarginHorizontal(geometry.expandedMarginHorizontalPx)
        }
        if (geometry.expandedPadding != applied.expandedPadding) {
            // In the top icon gravity the padding is unused; Material copies the stored Rect into the
            // margins when the item switches to the start one.
            itemView.setActiveIndicatorExpandedPadding(geometry.expandedPadding.toRect())
            val isVerticalPaddingChanged =
                geometry.expandedPadding.topPx != applied.expandedPadding.topPx ||
                    geometry.expandedPadding.bottomPx != applied.expandedPadding.bottomPx
            if (layout.iconGravity == TabsItemIconGravity.START && isVerticalPaddingChanged) {
                // Material copies the Rect's top and bottom into the margins only on a gravity switch or in
                // setChecked. Its layout listener only grows the pill; updateActiveIndicatorLayoutParams
                // recomputes the height, so a smaller padding shrinks it.
                itemView.setChecked(itemView.itemData?.isChecked == true)
                itemView.updateActiveIndicatorLayoutParams(itemView.width)
            }
        }

        state.appliedActiveIndicator = geometry

        return true
    }

    // Material implements the expanded padding as margins of the inner content container, and sets the start
    // and end ones only on a gravity change (NavigationBarItemView.updateItemIconGravity, Material 1.14.0).
    @SuppressLint("RestrictedApi", "PrivateResource") // NavigationBarItemView; the container has no public id.
    private fun applyExpandedPadding(
        itemView: NavigationBarItemView,
        layout: TabsItemLayout,
        padding: TabsExpandedPaddingPx,
    ) {
        val innerContentContainer = itemView.findViewById<View>(R.id.navigation_bar_item_inner_content_container) ?: return
        when (layout.iconGravity) {
            // Material clears only the left and right margins; our start and end would come back at the next
            // direction resolution.
            TabsItemIconGravity.TOP -> innerContentContainer.setRelativeMargins(0, 0)
            TabsItemIconGravity.START -> innerContentContainer.setRelativeMargins(padding.startPx, padding.endPx)
        }
    }

    // Material's layout listener grows a wrap-content pill by the inner content container's top and bottom margins,
    // but updateActiveIndicatorLayoutParams, which onSizeChanged posts and every pill setter runs, drops them, and the
    // listener runs again only when the container is laid out again (Material 1.14.0). This re-applies its rule; the
    // request is recovered, see TabsBottomNavigationView.reraiseLayoutRequestsLostDuringLayout.
    @SuppressLint("RestrictedApi", "PrivateResource") // NavigationBarItemView; the views have no public ids.
    internal fun restoreExpandedPaddingHeights(expandedWidthPx: (menuItemId: Int) -> Int?) {
        if (bottomNavigationView.itemIconGravity != NavigationBarView.ITEM_ICON_GRAVITY_START) {
            return
        }
        for (itemView in itemViews) {
            // Material's listener acts only on a wrap-content pill.
            if (expandedWidthPx(itemView.id) != NavigationBarView.ACTIVE_INDICATOR_WIDTH_WRAP_CONTENT) {
                continue
            }
            val innerContentContainer = itemView.findViewById<View>(R.id.navigation_bar_item_inner_content_container) ?: continue
            val margins = innerContentContainer.layoutParams as? ViewGroup.MarginLayoutParams ?: continue
            // Only the margins' height is lost: updateActiveIndicatorLayoutParams covers the container itself.
            if (margins.topMargin + margins.bottomMargin == 0) {
                continue
            }
            val pill = itemView.findViewById<View>(R.id.navigation_bar_item_active_indicator_view) ?: continue
            val heightPx = innerContentContainer.height + margins.topMargin + margins.bottomMargin
            // Material compares the measured height, but a GONE pill is never measured, so the request would repeat
            // on every bar layout.
            if (pill.layoutParams.height < heightPx) {
                pill.layoutParams = pill.layoutParams.apply { height = heightPx }
            }
        }
    }

    // Inset the icon so it renders at effectiveDp, centered within iconBoxDp.
    // Intrinsic-relative on purpose: Material FIT_CENTER-scales the drawable to the icon box,
    // so the intrinsic factor cancels and the glyph lands at effectiveDp/iconBoxDp of the box.
    private fun sizeIcon(
        icon: Drawable?,
        effectiveDp: Float,
        iconBoxDp: Float,
    ): Drawable? {
        if (icon == null || effectiveDp >= iconBoxDp) return icon
        val larger = maxOf(icon.intrinsicWidth, icon.intrinsicHeight)
        if (larger <= 0) return icon
        val insetPx = (larger * (iconBoxDp - effectiveDp) / (2f * effectiveDp)).toInt()
        return if (insetPx > 0) InsetDrawable(icon, insetPx) else icon
    }

    private val states =
        arrayOf(
            intArrayOf(-android.R.attr.state_enabled), // disabled
            intArrayOf(android.R.attr.state_selected), // selected
            intArrayOf(android.R.attr.state_focused), // focused
            intArrayOf(), // normal
        )

    internal fun updateSharedAppearance(
        tabBarAppearance: TabsAppearance?,
        defaults: TabsAppearanceDefaults,
        isTabBarHidden: Boolean,
    ) {
        bottomNavigationView.isVisible = !isTabBarHidden
        // A plain color in place of Material's MaterialShapeDrawable draws a prop color as is, without the
        // elevation overlay Material adds to colorSurface; the M3 container shape has no corners to lose.
        bottomNavigationView.setBackgroundColor(tabBarAppearance?.tabBarBackgroundColor ?: defaults.backgroundColor)

        val fontColors =
            intArrayOf(
                tabBarAppearance?.disabled?.tabBarItemTitleFontColor ?: defaults.disabled.titleFontColor,
                tabBarAppearance?.selected?.tabBarItemTitleFontColor ?: defaults.selected.titleFontColor,
                tabBarAppearance?.focused?.tabBarItemTitleFontColor ?: defaults.focused.titleFontColor,
                tabBarAppearance?.normal?.tabBarItemTitleFontColor ?: defaults.normal.titleFontColor,
            )
        bottomNavigationView.itemTextColor = ColorStateList(states, fontColors)

        val iconColors =
            intArrayOf(
                tabBarAppearance?.disabled?.tabBarItemIconColor ?: defaults.disabled.iconColor,
                tabBarAppearance?.selected?.tabBarItemIconColor ?: defaults.selected.iconColor,
                tabBarAppearance?.focused?.tabBarItemIconColor ?: defaults.focused.iconColor,
                tabBarAppearance?.normal?.tabBarItemIconColor ?: defaults.normal.iconColor,
            )
        bottomNavigationView.itemIconTintList = ColorStateList(states, iconColors)

        // LabelVisibilityMode
        // From docs: can be one of LABEL_VISIBILITY_AUTO, LABEL_VISIBILITY_SELECTED, LABEL_VISIBILITY_LABELED, or LABEL_VISIBILITY_UNLABELED

        val visibilityMode =
            when (tabBarAppearance?.tabBarItemLabelVisibilityMode) {
                "selected" -> NavigationBarView.LABEL_VISIBILITY_SELECTED
                "labeled" -> NavigationBarView.LABEL_VISIBILITY_LABELED
                "unlabeled" -> NavigationBarView.LABEL_VISIBILITY_UNLABELED
                else -> NavigationBarView.LABEL_VISIBILITY_AUTO
            }

        bottomNavigationView.labelVisibilityMode = visibilityMode

        // Material's setters below have no equality check: each one rebuilds the ripple of every item
        // view, which ends a running ripple, and lays every item view out again. Only the changed ones run.
        val rippleColor = tabBarAppearance?.tabBarItemRippleColor?.let(ColorStateList::valueOf) ?: defaults.rippleColor
        if (!bottomNavigationView.itemRippleColor.isSameAs(rippleColor)) {
            bottomNavigationView.itemRippleColor = rippleColor
        }

        // True like Material's: NavigationBarView enables the indicator when the style names one, and
        // TabsAppearanceDefaults.resolve requires it.
        val isActiveIndicatorEnabled = tabBarAppearance?.tabBarItemActiveIndicatorEnabled ?: true
        if (bottomNavigationView.isItemActiveIndicatorEnabled != isActiveIndicatorEnabled) {
            bottomNavigationView.isItemActiveIndicatorEnabled = isActiveIndicatorEnabled
        }
        val activeIndicatorColor =
            tabBarAppearance?.tabBarItemActiveIndicatorColor?.let(ColorStateList::valueOf)
                ?: defaults.activeIndicatorColor
        if (!bottomNavigationView.itemActiveIndicatorColor.isSameAs(activeIndicatorColor)) {
            bottomNavigationView.itemActiveIndicatorColor = activeIndicatorColor
        }
    }

    // Material gives each pill's drawable two owners: the pill view draws it as its background and the item's
    // ripple uses it as its mask. The drawable has one size, set by both: the pill view to the pill, the ripple
    // to the icon box. After a ripple, a redraw without a new layout (rotation, screen off and on) draws the
    // pill at the icon box's size, so the pill view gets its own copy (undocumented, Material 1.14.0).
    @SuppressLint("RestrictedApi", "PrivateResource") // NavigationBarItemView; the pill view has no public id.
    internal fun separateActiveIndicatorsFromRipples() {
        for (itemView in itemViews) {
            val drawable = itemView.activeIndicatorDrawable ?: continue
            val indicatorView =
                itemView
                    .findViewById<View>(R.id.navigation_bar_item_active_indicator_view)
                    ?.takeIf { it.background === drawable } ?: continue
            // A drawable notifies one callback, and a ripple built around it takes that role from the pill view.
            // A pill view that already holds its own copy stays the callback and is skipped.
            if (drawable.callback !== indicatorView) {
                indicatorView.background = drawable.constantState?.newDrawable()?.mutate() ?: continue
            }
        }
    }

    // ColorStateList has no equals. Non-stateful lists compare by value, stateful ones by identity:
    // Resources returns the same instance for the style's list while the theme is unchanged
    // (undocumented), so a changed theme pushes again.
    private fun ColorStateList?.isSameAs(other: ColorStateList?): Boolean =
        this === other || (this != null && other != null && !isStateful && !other.isStateful && defaultColor == other.defaultColor)

    @SuppressLint("RestrictedApi", "PrivateResource") // NavigationBarItemView; the label views have no public ids.
    internal fun updateFontStyles(
        tabBarAppearance: TabsAppearance?,
        defaults: TabsAppearanceDefaults,
    ) {
        val smallSizeSp = tabBarAppearance?.tabBarItemTitleSmallLabelFontSize
        val largeSizeSp = tabBarAppearance?.tabBarItemTitleLargeLabelFontSize
        val inactive = resolveTitleStyle(tabBarAppearance, smallSizeSp, defaults.inactiveLabel)
        val active = resolveTitleStyle(tabBarAppearance, largeSizeSp, defaults.activeLabel)
        val horizontalInactive = resolveTitleStyle(tabBarAppearance, smallSizeSp, defaults.horizontalInactiveLabel)
        val horizontalActive = resolveTitleStyle(tabBarAppearance, largeSizeSp, defaults.horizontalActiveLabel)

        for (itemView in itemViews) {
            inactive.applyTo(itemView.findViewById(R.id.navigation_bar_item_small_label_view))
            active.applyTo(itemView.findViewById(R.id.navigation_bar_item_large_label_view))
            // The labels of the start icon gravity have no ids. They exist from construction and are
            // attached on the first switch to that gravity, inactive first, active second
            // (NavigationBarItemView.initializeDefaultExpandedLabelGroupViews).
            horizontalInactive.applyTo(itemView.expandedLabelGroup.getChildAt(0) as TextView)
            horizontalActive.applyTo(itemView.expandedLabelGroup.getChildAt(1) as TextView)
        }
    }

    private fun resolveTitleStyle(
        tabBarAppearance: TabsAppearance?,
        sizeSp: Float?,
        label: TextAppearanceDefaults,
    ): TitleStyle =
        TitleStyle(
            sizePx = sizeSp?.takeIf { it > 0 }?.let(bottomNavigationView::spToPx) ?: label.textSizePx,
            typeface =
                titleFontResolver.resolveTypeface(
                    label.typeface,
                    tabBarAppearance?.tabBarItemTitleFontFamily,
                    tabBarAppearance?.tabBarItemTitleFontWeight,
                    tabBarAppearance?.tabBarItemTitleFontItalic,
                ),
        )

    private class TitleStyle(
        val sizePx: Float,
        val typeface: Typeface,
    ) {
        fun applyTo(label: TextView) {
            // The size is px; TextView.setTextSize defaults to sp.
            label.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx)
            label.typeface = typeface
        }
    }

    internal fun applyTitle(
        menuItem: MenuItem,
        item: TabsContainerItem,
    ) {
        menuItem.title = item.tabTitle
    }

    internal fun applyIcon(
        menuItem: MenuItem,
        item: TabsContainerItem,
        defaults: TabsAppearanceDefaults,
        iconBoxDp: Float,
    ) {
        // Sized per slot: a StateListDrawable's intrinsic size follows its current state, so a
        // single inset computed from one child would mis-size the other when their resolutions differ.
        val effectiveDp = effectiveIconSizeDp(item, defaults)
        val iconDrawable = sizeIcon(item.iconDrawable, effectiveDp, iconBoxDp)
        val selectedIconDrawable = sizeIcon(item.selectedIconDrawable, effectiveDp, iconBoxDp)
        menuItem.icon =
            if (selectedIconDrawable != null && iconDrawable != null) {
                StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_checked), selectedIconDrawable.mutate())
                    addState(intArrayOf(), iconDrawable.mutate())
                }
            } else {
                iconDrawable
            }
    }

    internal fun updateBadgeAppearance(
        menuItem: MenuItem,
        item: TabsContainerItem,
        appearance: TabsAppearance?,
        defaults: TabsAppearanceDefaults,
    ) {
        val menuItemId = menuItem.itemId
        val badgeValue = item.badgeValue

        if (badgeValue == null) {
            val badge = bottomNavigationView.getBadge(menuItemId)
            badge?.isVisible = false

            return
        }

        val badgeValueNumber = badgeValue.toIntOrNull()

        val badge = bottomNavigationView.getOrCreateBadge(menuItemId)
        badge.isVisible = true

        badge.clearText()
        badge.clearNumber()

        if (badgeValueNumber != null) {
            badge.number = badgeValueNumber
        } else if (badgeValue != "") {
            badge.text = badgeValue
        }

        // Styling
        badge.badgeTextColor = appearance?.tabBarItemBadgeTextColor ?: defaults.badgeTextColor
        badge.backgroundColor = appearance?.tabBarItemBadgeBackgroundColor ?: defaults.badgeBackgroundColor
    }

    companion object {
        const val TAG = "TabsAppearanceApplicator"
    }
}

/**
 * The active indicator sizes of one NavigationBarItemView in px, one per setter. Material reads
 * [heightPx] only in the top icon gravity, [widthPx] in the start one only as the minimum width of a
 * wrap-content pill, and the expanded fields only in the start one. [expandedWidthPx] is encoded as
 * [TabsAppearanceDefaults.activeIndicatorExpandedWidthPx] is.
 */
internal data class TabsActiveIndicatorGeometry(
    val widthPx: Int,
    val heightPx: Int,
    val expandedWidthPx: Int,
    val expandedHeightPx: Int,
    val expandedMarginHorizontalPx: Int,
    val expandedPadding: TabsExpandedPaddingPx,
) {
    companion object {
        fun fromStyle(defaults: TabsAppearanceDefaults): TabsActiveIndicatorGeometry =
            TabsActiveIndicatorGeometry(
                widthPx = defaults.activeIndicatorWidthPx,
                heightPx = defaults.activeIndicatorHeightPx,
                expandedWidthPx = defaults.activeIndicatorExpandedWidthPx,
                expandedHeightPx = defaults.activeIndicatorExpandedHeightPx,
                expandedMarginHorizontalPx = defaults.activeIndicatorExpandedMarginHorizontalPx,
                expandedPadding = defaults.activeIndicatorExpandedPadding,
            )
    }
}
