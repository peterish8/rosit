# Roshini feature review checklist

Run this review for every major flow. Record the build, screen or flow, dataset, device or emulator, and evidence. Give one point for a verified pass. Record failures, items awaiting evidence, and genuinely inapplicable items with a reason. Report **passed / applicable** and the number inapplicable out of 25.

1. [ ] The user can reach the first useful outcome with minimal effort.
2. [ ] Core navigation and Back behave predictably and preserve relevant state.
3. [ ] The screen has one clear primary action and a visible next step.
4. [ ] Labels describe the effect of actions, especially sharing, deletion, and privacy.
5. [ ] Optional details and advanced controls appear in context.
6. [ ] Common actions are thumb-reachable and touch targets are at least 48dp.
7. [ ] Layout uses clear grouping, whitespace, and consistent Cherry Letters components.
8. [ ] Text, controls, focus, and selection remain distinguishable in both themes.
9. [ ] Large fonts, long text, and mixed Tamil and English remain usable.
10. [ ] TalkBack, focus order, and state announcements work through the full flow.
11. [ ] Reduced motion and non-gesture alternatives preserve every outcome.
12. [ ] Empty and sparse content provide a useful next action.
13. [ ] Partial data and partial success identify what is available and recoverable.
14. [ ] Necessary loading and progress are accurate and responsive.
15. [ ] Success feedback reflects committed state.
16. [ ] Errors explain what happened and offer retry or another usable route.
17. [ ] Cancellation and Back leave data and drafts in a predictable state.
18. [ ] Permission denial has a clear explanation and fallback where possible.
19. [ ] Promised offline actions work without waiting on a network.
20. [ ] Rotation, interruption, relaunch, and process death restore the correct state.
21. [ ] Relevant runtime budgets have measured evidence or a recorded gap.
22. [ ] Private content stays behind the lock and permission boundary where applicable.
23. [ ] Suggestions have real provenance, respect exclusions, and are dismissible.
24. [ ] Destructive actions have clear scope, confirmation when appropriate, and recovery where supported.
25. [ ] Illustration, motion, and haptics support the task or its emotional moment and respect user preferences.

Classify findings as P0 blocker, P1 major, P2 moderate, or P3 polish. Fix the highest-impact issues first, run relevant tests, and capture before-and-after evidence where possible. Keep source inspection, automation, emulator runs, physical-device observation, and performance measurements distinct. Use the [accessibility spec](ACCESSIBILITY.md) and [performance budget](PERFORMANCE_BUDGET.md) for detailed checks.
