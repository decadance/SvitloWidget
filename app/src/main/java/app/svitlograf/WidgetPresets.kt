package app.svitlograf

import app.svitlograf.widget.WidgetPreset

// The widget picker's ready-made widgets. The manifest names these classes, and a widget placed
// from one is stored under its name: never rename or move them.

/** 2×2 widget with the countdown look. */
class WidgetCountdown : Widget(WidgetPreset.COUNTDOWN)

/** 2×2 widget with the dial look. */
class WidgetDial : Widget(WidgetPreset.DIAL)

/** 1×1 widget with the shape look. */
class WidgetShape : Widget(WidgetPreset.SHAPE)

/** 1×1 widget with the ring look. */
class WidgetRing : Widget(WidgetPreset.RING)

/** 2×1 widget with the pill look. */
class WidgetPill : Widget(WidgetPreset.PILL)

/** 1×2 widget with the column look. */
class WidgetColumn : Widget(WidgetPreset.COLUMN)

/** 4×1 widget with the bar look. */
class WidgetBar : Widget(WidgetPreset.BAR)

/** 4×1 widget with no background. */
class WidgetGlance : Widget(WidgetPreset.GLANCE)
