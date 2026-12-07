package app.svitlograf.model

/**
 * A way the widget can look at some size. The names after "layout" are upstream's compact layouts
 * (`widget_c11a`, …) that each look mirrors. The ordinal is not stored: a look is stored as its
 * index in [WidgetSizeClass.looks].
 */
enum class WidgetLook {
    /** A tile with the status badge and the countdown (upstream `widget_c11a`). */
    SHAPE,

    /** A ring that shows how much of the current state has passed (`widget_c11b`). */
    RING,

    /** The next change time, big, on a tinted tile (`widget_c11c`). */
    TIME,

    /** Status, next change and the countdown on two lines (`widget_c21a`). */
    STATUS,

    /** The countdown over today's bar (`widget_c21b`). */
    COUNTDOWN_BAR,

    /** A tinted pill with the countdown (`widget_c21c`). */
    PILL,

    /** Today as a vertical bar (`widget_c12a`). */
    DAY,

    /** A column: badge, status, time and countdown (`widget_c12b`). */
    COLUMN,

    /** Today as a dial with the countdown inside (`widget_c22a`). */
    DIAL,

    /** The countdown over today's bar (`widget_c22b`). */
    COUNTDOWN,

    /** Today's and tomorrow's bars under a status chip (`widget_c22c`). */
    TWO_DAYS,

    /** Status, countdown and today's bar in one row (`widget_c41a`). */
    BAR,

    /** Text only, straight on the wallpaper (`widget_c41b`). */
    NO_BACKGROUND,

    /** Wide countdown with the bar and a refresh button (`widget_c42a`). */
    WIDE_COUNTDOWN,

    /** Wide dial next to the texts (`widget_c42b`). */
    WIDE_DIAL,

    /** The classic widget at the size (drawn by the classic path, not by a look). */
    CLASSIC,

    /** The classic widget with a big countdown on top (upstream `widget_hero`). */
    BIG_COUNTDOWN,

    /** The classic widget with the countdown pill. */
    COUNTDOWN_PILL;

    /** Whether the classic widget draws this look. */
    val classic: Boolean
        get() = this == CLASSIC || this == BIG_COUNTDOWN || this == COUNTDOWN_PILL
}
