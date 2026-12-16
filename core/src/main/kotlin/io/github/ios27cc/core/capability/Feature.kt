package io.github.ios27cc.core.capability

/**
 * A user-visible effect and the hook points it needs.
 *
 * [required] must all resolve; when [anyOf] is not empty, at least one of them must resolve too.
 */
enum class Feature(
    val required: Set<HookPoint>,
    val anyOf: Set<HookPoint> = emptySet(),
) {
    /** Liquid Glass fill and rim on every BoxWithOutline surface of the quick settings panel. */
    QS_GLASS_SURFACES(
        required = setOf(
            HookPoint.QS_BOX_WITH_OUTLINE,
            HookPoint.COMPOSE_BORDER_COLOR,
            HookPoint.COMPOSE_BACKGROUND_COLOR,
        ),
    ),

    /** Gradient fills drawn with the firmware's own Compose Brush classes. */
    QS_BRUSH_GRADIENTS(
        required = setOf(
            HookPoint.QS_BOX_WITH_OUTLINE,
            HookPoint.COMPOSE_BACKGROUND_COLOR,
            HookPoint.COMPOSE_BACKGROUND_BRUSH,
            HookPoint.COMPOSE_COLOR_BOX,
        ),
        anyOf = setOf(
            HookPoint.COMPOSE_LINEAR_GRADIENT,
            HookPoint.COMPOSE_LINEAR_GRADIENT_DEFAULT,
            HookPoint.COMPOSE_VERTICAL_GRADIENT_DEFAULT,
        ),
    ),

    /** iOS-like continuous corners on icon + text tiles. */
    QS_TILE_CORNERS(
        required = setOf(
            HookPoint.QS_BOX_WITH_OUTLINE,
            HookPoint.COMPOSE_ROUNDED_PERCENT,
            HookPoint.QS_ICON_TEXT_TILE_BACKGROUND,
        ),
    ),

    /** Brightness / volume slider fill and thumb. */
    QS_SLIDER_STYLE(required = setOf(HookPoint.QS_SLIDER_TRACK_DRAW)),

    /** Turning off One UI's see-through fade while a slider is dragged. */
    QS_SEE_THROUGH_CONTROL(required = setOf(HookPoint.QS_SEE_THROUGH_CONTAINER)),

    /** Translucent notification cards. */
    NOTIFICATION_GLASS(required = setOf(HookPoint.NOTIF_BG_SET_TINT)),

    /** Larger notification corner radii. */
    NOTIFICATION_CORNERS(required = setOf(HookPoint.NOTIF_BG_SET_RADIUS)),

    /** Specular rim around notification cards. */
    NOTIFICATION_RIM(
        required = setOf(
            HookPoint.NOTIF_BG_ON_DRAW,
            HookPoint.NOTIF_BG_FIELD_BACKGROUND,
            HookPoint.NOTIF_BG_FIELD_CORNER_RADII,
            HookPoint.NOTIF_BG_FIELD_CLIP_TOP,
            HookPoint.NOTIF_BG_FIELD_CLIP_BOTTOM,
        ),
    ),
}
