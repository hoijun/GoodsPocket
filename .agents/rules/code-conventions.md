# Code Conventions

Read [Implementation Design](implementation-design.md) when implementing or refactoring code.

## Kotlin Style

- Follow the official Kotlin coding conventions and the established project style.
- Use 4 spaces for indentation and do not use tabs.
- Use trailing commas in multiline declarations, calls, collections, and argument lists.
- Use `PascalCase` for types, `camelCase` for functions and properties, and `UPPER_SNAKE_CASE` for constants.
- Name Boolean properties and functions with `is`, `has`, `can`, or `should` when appropriate.
- Prefer immutable `val`, read-only collections, and immutable state models.
- Use exhaustive `when` expressions for closed state sets.
- Avoid `!!`; use null-safe operations or an explicit contract check.
- Use `require` for invalid caller input and `check` for invalid internal state.
- Keep visibility as narrow as possible.
- Do not use wildcard imports.
- Do not suppress compiler or lint warnings without a nearby explanation.
- Comments should explain why a decision exists, not restate what the code does.

## Exceptions and Cancellation

- Catch the narrowest meaningful exception type.
- Catch `Exception` or `Throwable` only at an application or infrastructure boundary.
- A broad catch must rethrow `CancellationException` before translating or reporting the failure.
- Do not use exceptions for expected absence, validation failure, or no-op outcomes; use a nullable value or a focused result type.
- Do not silently discard an exception or replace it without preserving the original cause.

## File Formatting

- Follow the existing file-local style and use one blank line between top-level declarations and independent logical blocks.
- Do not add a blank line before `else`, `catch`, `finally`, chained calls, or closely related statements.
- Do not use multiple consecutive blank lines.
- Remove trailing whitespace and end every text file with a newline.
- Do not reformat unrelated code or unrelated sections.
- Use configured formatting and static-analysis tasks when they exist; do not claim `ktlint` or `detekt` validation when the project has no such task.

## Dependencies and Sensitive Data

- Add and version dependencies through `gradle/libs.versions.toml`.
- Reuse the standard library or existing dependencies when sufficient.
- Do not add a dependency without a concrete use case.
- Never commit API keys, signing credentials, access tokens, personal data, or machine-specific configuration.
- Do not log personal collection data, prices, reservation identifiers, or other user-sensitive values.
