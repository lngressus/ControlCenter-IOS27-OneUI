package io.github.ios27cc.core.capability

/** What the module does with a resolved member. */
enum class HookRole {
    /** The method is intercepted. */
    HOOK,

    /** The member is called or read reflectively; nothing is intercepted. */
    HELPER,

    /** The method is deoptimized so that a hooked callee inlined into it is reached. */
    DEOPTIMIZE,

    /** A field read reflectively. [HookPoint.parameterTypes] holds the single field type. */
    FIELD,
}

private const val MODIFIER = "androidx.compose.ui.Modifier"
private const val SHAPE = "androidx.compose.ui.graphics.Shape"
private const val BRUSH = "androidx.compose.ui.graphics.Brush"
private const val BRUSH_COMPANION = "androidx.compose.ui.graphics.Brush\$Companion"
private const val COMPOSER = "androidx.compose.runtime.Composer"
private const val FUNCTION0 = "kotlin.jvm.functions.Function0"
private const val FUNCTION1 = "kotlin.jvm.functions.Function1"
private const val FUNCTION2 = "kotlin.jvm.functions.Function2"
private const val FUNCTION3 = "kotlin.jvm.functions.Function3"
private const val QS_TILES = "com.android.systemui.samsung.quicksetting.ui.tiles"
private const val NOTIFICATION_ROW = "com.android.systemui.statusbar.notification.row"

/**
 * Every SystemUI / Compose member the module touches on One UI 9 (SM-A566E, A566EXXUEDZJ1).
 *
 * Names were taken from the decompiled firmware: Kotlin mangled names such as
 * `BoxWithOutline-8QY48No` are the real JVM names that jadx displays as `m1909BoxWithOutline8QY48No`.
 * Compose classes are not obfuscated in this firmware, but R8 removed unused overloads, so every
 * helper is optional and probed before use.
 */
enum class HookPoint(
    val className: String,
    val memberName: String,
    val parameterTypes: List<String>,
    val role: HookRole,
) {
    QS_BOX_WITH_OUTLINE(
        "com.android.systemui.samsung.quicksetting.ui.common.uielement.BoxWithOutlineKt",
        "BoxWithOutline-8QY48No",
        listOf(
            MODIFIER, "boolean", "float", "long", "long",
            "androidx.compose.foundation.shape.RoundedCornerShape", FUNCTION2, COMPOSER, "int", "int",
        ),
        HookRole.HOOK,
    ),
    COMPOSE_BORDER_COLOR(
        "androidx.compose.foundation.BorderKt",
        "border-xT4_qwU",
        listOf(MODIFIER, "float", "long", SHAPE),
        HookRole.HOOK,
    ),
    COMPOSE_BACKGROUND_COLOR(
        "androidx.compose.foundation.BackgroundKt",
        "background-bw27NRU",
        listOf(MODIFIER, "long", SHAPE),
        HookRole.HOOK,
    ),
    COMPOSE_BACKGROUND_BRUSH(
        "androidx.compose.foundation.BackgroundKt",
        "background",
        listOf(MODIFIER, BRUSH, SHAPE, "float"),
        HookRole.HELPER,
    ),
    COMPOSE_BORDER_BRUSH(
        "androidx.compose.foundation.BorderKt",
        "border-ziNgDLE",
        listOf(MODIFIER, "float", BRUSH, SHAPE),
        HookRole.HELPER,
    ),
    COMPOSE_BORDER_STROKE(
        "androidx.compose.foundation.BorderKt",
        "border",
        listOf(MODIFIER, "androidx.compose.foundation.BorderStroke", SHAPE),
        HookRole.HELPER,
    ),
    COMPOSE_BORDER_STROKE_CTOR(
        "androidx.compose.foundation.BorderStroke",
        "<init>",
        listOf("float", BRUSH, "kotlin.jvm.internal.DefaultConstructorMarker"),
        HookRole.HELPER,
    ),
    COMPOSE_LINEAR_GRADIENT(
        BRUSH_COMPANION,
        "linearGradient-mHitzGk",
        listOf("java.util.List", "long", "long", "int"),
        HookRole.HELPER,
    ),
    COMPOSE_LINEAR_GRADIENT_DEFAULT(
        BRUSH_COMPANION,
        "linearGradient-mHitzGk\$default",
        listOf(BRUSH_COMPANION, "java.util.List", "long", "long", "int"),
        HookRole.HELPER,
    ),
    COMPOSE_VERTICAL_GRADIENT_DEFAULT(
        BRUSH_COMPANION,
        "verticalGradient-8A-3gB4\$default",
        listOf(BRUSH_COMPANION, "kotlin.Pair[]", "float", "int"),
        HookRole.HELPER,
    ),
    COMPOSE_COLOR_BOX(
        "androidx.compose.ui.graphics.Color",
        "box-impl",
        listOf("long"),
        HookRole.HELPER,
    ),
    COMPOSE_ROUNDED_PERCENT(
        "androidx.compose.foundation.shape.RoundedCornerShapeKt",
        "RoundedCornerShape",
        listOf("int"),
        HookRole.HELPER,
    ),
    QS_ICON_TEXT_TILE_BACKGROUND(
        "$QS_TILES.IconTextTileBackgroundKt",
        "IconTextTileBackground",
        listOf(
            "com.android.systemui.samsung.quicksetting.ui.base.spannablegrid.SpannableGridTileScope",
            "java.lang.String", COMPOSER, "int",
        ),
        HookRole.HOOK,
    ),
    QS_ROUND_ICON(
        "$QS_TILES.RoundIconKt",
        "RoundIcon-It-hVyY",
        listOf(
            MODIFIER, FUNCTION0, FUNCTION0, "androidx.compose.ui.graphics.painter.Painter", "long",
            "androidx.compose.ui.layout.ContentScale", "boolean", "boolean", "float", "java.lang.String",
            "boolean", "boolean", COMPOSER, "int", "int",
        ),
        HookRole.HOOK,
    ),
    QS_BIDIRECTIONAL_BAR(
        "$QS_TILES.BidirectionalBarKt",
        "BidirectionalBar-Ld4roP0",
        listOf(
            MODIFIER, FUNCTION0, "long", "float", "boolean", "boolean", "boolean", FUNCTION1, FUNCTION0,
            FUNCTION0, FUNCTION1, FUNCTION1, FUNCTION1, "boolean", "boolean", FUNCTION1,
            "android.graphics.drawable.Drawable", COMPOSER, "int",
        ),
        HookRole.HOOK,
    ),
    QS_SLIDER_TRACK_DRAW(
        "$QS_TILES.BidirectionalBarKt",
        "drawBidirectionalBarTrackProgressThumbContent-Uzs9YN0",
        listOf(
            "androidx.compose.ui.graphics.drawscope.DrawScope", FUNCTION0, "boolean",
            "androidx.compose.ui.unit.LayoutDirection", "long", "long", "long",
        ),
        HookRole.HOOK,
    ),
    QS_SEE_THROUGH_CONTAINER(
        "com.android.systemui.samsung.quicksetting.ui.base.seethrough.SeeThroughKt",
        "SeeThroughContainer",
        listOf("com.android.compose.animation.scene.ContentScope", "boolean", FUNCTION1, FUNCTION3, COMPOSER, "int"),
        HookRole.HOOK,
    ),
    NOTIF_BG_SET_TINT(
        "$NOTIFICATION_ROW.NotificationBackgroundView",
        "setTint",
        listOf("int"),
        HookRole.HOOK,
    ),
    NOTIF_BG_SET_RADIUS(
        "$NOTIFICATION_ROW.NotificationBackgroundView",
        "setRadius",
        listOf("float", "float"),
        HookRole.HOOK,
    ),
    NOTIF_BG_ON_DRAW(
        "$NOTIFICATION_ROW.NotificationBackgroundView",
        "onDraw",
        listOf("android.graphics.Canvas"),
        HookRole.HOOK,
    ),
    NOTIF_BG_FIELD_BACKGROUND(
        "$NOTIFICATION_ROW.NotificationBackgroundView",
        "mBackground",
        listOf("androidx.appcompat.graphics.drawable.SeslRecoilDrawable"),
        HookRole.FIELD,
    ),
    NOTIF_BG_FIELD_CORNER_RADII(
        "$NOTIFICATION_ROW.NotificationBackgroundView",
        "mCornerRadii",
        listOf("float[]"),
        HookRole.FIELD,
    ),
    NOTIF_BG_FIELD_CLIP_TOP(
        "$NOTIFICATION_ROW.NotificationBackgroundView",
        "mClipTopAmount",
        listOf("int"),
        HookRole.FIELD,
    ),
    NOTIF_BG_FIELD_CLIP_BOTTOM(
        "$NOTIFICATION_ROW.NotificationBackgroundView",
        "mClipBottomAmount",
        listOf("int"),
        HookRole.FIELD,
    ),
    NOTIF_ROW_SET_BACKGROUND_TINT(
        "$NOTIFICATION_ROW.ActivatableNotificationView",
        "setBackgroundTintColor",
        listOf("int"),
        HookRole.DEOPTIMIZE,
    ),
    NOTIF_ROW_APPLY_ROUNDNESS(
        "$NOTIFICATION_ROW.ActivatableNotificationView",
        "applyRoundnessAndInvalidate",
        emptyList(),
        HookRole.DEOPTIMIZE,
    ),
    APP_CALL_APPLICATION_ON_CREATE(
        "android.app.Instrumentation",
        "callApplicationOnCreate",
        listOf("android.app.Application"),
        HookRole.HOOK,
    ),
    ;

    /** Name without the Kotlin inline-class mangling suffix, used to find a relocated member. */
    val baseName: String
        get() = MangledName.baseName(memberName)

    val displaySignature: String
        get() = "${className.substringAfterLast('.')}#$memberName(${parameterTypes.joinToString { it.substringAfterLast('.') }})"
}

/**
 * Kotlin mangles functions with inline-class parameters as `name-XXXXXXX`: a 7 character hash
 * that may itself contain `-` or `_` (`RoundIcon-It-hVyY`, `verticalGradient-8A-3gB4`).
 */
object MangledName {
    private val suffix = Regex("-[A-Za-z0-9_\\-]{7}(\\\$default)?\$")

    fun baseName(name: String): String {
        val defaultSuffix = if (name.endsWith("\$default")) "\$default" else ""
        val match = suffix.find(name) ?: return name
        return name.substring(0, match.range.first) + defaultSuffix
    }

    fun isMangled(name: String): Boolean = suffix.containsMatchIn(name)
}
