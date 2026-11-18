package com.swmansion.rnscreens.core.containers.tabs.appearance

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.MenuItem
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import com.google.android.material.R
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

    // Material allows only one icon size for all items; iconBoxDp is the largest effective per-tab size.
    internal fun applyIconBox(iconBoxDp: Float) {
        val iconBoxPx = dpToPxRounded(iconBoxDp)
        if (bottomNavigationView.itemIconSize != iconBoxPx) {
            bottomNavigationView.itemIconSize = iconBoxPx
        }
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
        val widthPx =
            when (layout.iconGravity) {
                TabsItemIconGravity.TOP -> dpToPxRounded(effectiveIndicatorWidthDp(item, defaults))
                // Material takes this width as the minimum of the pill that hugs icon and label, and requests
                // layout on every pass while the minimum keeps the pill wider than its content. So it is an
                // icon-only item's content, capped at the style's width.
                TabsItemIconGravity.START ->
                    minOf(
                        defaults.activeIndicatorWidthPx,
                        dpToPxRounded(iconBoxDp) + defaults.activeIndicatorExpandedHorizontalPaddingPx,
                    )
            }
        val heightPx = dpToPxRounded(effectiveIndicatorHeightDp(item, defaults))
        // A fresh item view holds the style's size: NavigationBarView reads it from
        // itemActiveIndicatorStyle and the menu view pushes it to every new item view.
        val isAlreadyApplied =
            widthPx == (state.appliedActiveIndicatorWidthPx ?: defaults.activeIndicatorWidthPx) &&
                heightPx == (state.appliedActiveIndicatorHeightPx ?: defaults.activeIndicatorHeightPx)
        if (isAlreadyApplied) {
            return true
        }
        val itemView =
            bottomNavigationView.menuViewGroup.children.firstOrNull { it.id == menuItem.itemId } as? NavigationBarItemView
                ?: return false
        // NavigationBarItemView is restricted Material API. Without it, Material only offers one active
        // indicator size for the whole tab bar (BottomNavigationView.itemActiveIndicatorWidth/Height).
        itemView.setActiveIndicatorWidth(widthPx)
        itemView.setActiveIndicatorHeight(heightPx)

        state.appliedActiveIndicatorWidthPx = widthPx
        state.appliedActiveIndicatorHeightPx = heightPx

        return true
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

        // Ripple color
        bottomNavigationView.itemRippleColor =
            tabBarAppearance?.tabBarItemRippleColor?.let(ColorStateList::valueOf)
                ?: defaults.rippleColor

        // Active Indicator
        bottomNavigationView.isItemActiveIndicatorEnabled =
            tabBarAppearance?.tabBarItemActiveIndicatorEnabled ?: true
        bottomNavigationView.itemActiveIndicatorColor =
            tabBarAppearance?.tabBarItemActiveIndicatorColor?.let(ColorStateList::valueOf)
                ?: defaults.activeIndicatorColor
    }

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

        for (child in bottomNavigationView.menuViewGroup.children) {
            val itemView = child as? NavigationBarItemView ?: continue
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
