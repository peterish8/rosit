# Build, simplify and migrate

## New work

Trace an existing feature with a similar boundary. Reuse its error reporting, validation, tests and release conventions. For a new project, choose a representative input and an expected result before adding infrastructure.

Prefer a complete path through the real interface, business rule and storage boundary. Verify that path before expanding to variants. If a stub is necessary, state exactly what it replaces and what remains untested. Keep each change small enough to identify which assumption failed.

## Refactoring

Search for behavior, configuration, runtime registration, dynamic imports and exported contracts. Zero text matches alone cannot prove code is unused. For a public API, account for consumers outside the checkout. Preserve behavior with representative characterization tests before restructuring it.

Require an abstraction to pay for itself with a known consumer or demonstrable reduction in repeated decision logic. Prefer clear ownership over indirection. Remove temporary adapters once all in-scope consumers have migrated and rollback requirements permit removal. Defer uncertain removals.

## Data and API changes

Group callers by behavior rather than file location. Choose a caller with an error path. Compare old and new outputs for empty input, valid input and one unsupported case. Preserve observable ordering, errors, nullability and units. Stop bulk conversion if an unapproved public contract would change.

For retried operations, use a disposable fixture to test duplicate delivery and interruption after an intermediate write. Verify the resulting state independently. Determine whether avoiding shared writes is simpler than coordinating them. Where concurrency remains necessary, exercise conflicts deliberately.

For a large migration, prefer a dry run, a bounded trial and an explicit rollback path. Check compatibility with older readers and writers during rollout. Do not execute live migrations without authority.

## CI and delivery

Inspect the real workflow and existing required checks. Separate queue time, cold setup, build, test and upload. Optimize the dependency chain that determines completion. Validate the inventory of executed tests and the propagation of failures. Never improve a metric by hiding skipped work.

If publication is requested and authorized, verify the delivered artifact through its actual consumer. If it is outside scope, report the local result without calling it deployed.

## Example invocation

`$astra-ambition Migrate <CURRENT_API> to <TARGET_API>. Test one representative caller and its failure path first. Continue through compatible callers, preserve public behavior and report exceptions. No deployment.`
