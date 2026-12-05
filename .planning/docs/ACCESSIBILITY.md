# Accessibility and contrast

| Area | Design requirement | Review |
| --- | --- | --- |
| Contrast | Target 4.5:1 for normal text, 3:1 for large text and essential control boundaries. Use Cocoa Ink on pastel surfaces. Reserve Rosewater for decoration. Use Porcelain on Cherry Jam and dark text on Midnight's light primary fill. | Check actual rendered backgrounds, including photo scrims, focus, and selection in both themes. Muted Mauve on Ballet Pink is about 4.31:1, below the normal-text target. |
| Colour independence | Pair colour with a label, icon, outline, or checked state. | Distinguish active tabs, errors, audio states, and selected buckets without relying on hue. |
| Touch and layout | Maintain at least 48dp targets, thumb-reachable actions, and safe system and keyboard insets. | Exercise narrow screens, large text and display scaling, and long text. Allow rows to wrap and layouts to reflow. |
| Text and language | Use readable system-scaled type and a Tamil-capable fallback. Keep decorative letterforms out of action labels and essential text. | Inspect mixed Tamil and English, long names, dates, and localized actions for clipping and reading order. |
| TalkBack and focus | Label actionable icons, expose selected states, order content logically, and announce significant changes once. | Complete save, retry, unlock, restore, and navigation without looking at the screen. Check focus on sheet open and return. |
| Motion and input | Respect reduced motion and haptic settings. Supply tap or keyboard-accessible alternatives to dragging, pinching, and swipe dismissal. | Complete each flow with motion disabled and gestures unused. Decorative illustrations stay out of the accessibility tree. |

Review empty, loading, error, and completed states in addition to the normal flow. See the [review checklist](UX_QUALITY_CHECKLIST.md).
