# Implementation Design

## Readability and Maintainability

- When implementing features, balance readability and maintainability so that the behavior is easy to follow and changes stay localized.
- Choose the simplest structure that meets current requirements. Introduce abstractions when they clarify responsibilities or remove duplication that would otherwise make changes error-prone.
- Small, local duplication is acceptable when sharing it would add indirection and make the code harder to understand. Revisit the trade-off as actual use cases evolve.

## Issue Fixes

- Identify and fix an issue's root cause at the owning boundary instead of masking its symptoms.
- Change or remove existing code first. Add code only when it is necessary to resolve the cause and preserve the required behavior; do not add redundant state, wrappers, or speculative infrastructure.
- Verify the cause with a focused reproduction and keep a regression test for the corrected behavior.

## Naming and Responsibility

- Use descriptive domain names.
- Avoid vague names such as `Manager`, `Helper`, `Utils`, `Data`, or `Info` without a focused responsibility.
- Keep one primary public type or responsibility per Kotlin file.
- Keep small private types and extensions with the code they support.
- Do not create catch-all `Utils`, `Extensions`, or `Common` files.
- Keep production Kotlin files at 600 lines or fewer.
- Prefer extracting a cohesive type over moving arbitrary functions only to satisfy the line limit.

## Functions

- Keep functions focused on one responsibility.
- Prefer guard clauses over deeply nested conditionals.
- Prefer expression bodies for short, readable functions.
- Use named arguments when a call has multiple parameters of the same type or when meaning is not obvious.
- Avoid Boolean parameters that substantially change behavior; use separate functions or a descriptive type.
- Do not perform hidden writes or unrelated state changes in functions named as reads.
- When a function requires many related primitive parameters, introduce a focused parameter model.

## API and Type Design

- Avoid `Pair`, `Triple`, `Map<String, Any?>`, and primitive-heavy return values in production APIs; introduce a focused named type.
- Expose read-only collection interfaces and never leak an internally mutable collection.
- Declare explicit return and property types for public or cross-package APIs when inference could leak an implementation or platform type.
- Use a property only when the value is cheap, deterministic, side-effect-free, and does not throw; otherwise use a function.
- Prefer an enum or sealed hierarchy over strings or multiple Booleans for a closed state.

## Abstractions and Scope Functions

- Prefer an existing project pattern before introducing a new wrapper or abstraction.
- Add an abstraction only when it owns an invariant or boundary, removes meaningful duplication, or clarifies multiple call sites.
- Do not create a pass-through wrapper or helper for a single call site unless it owns a real contract.
- Keep extension functions close to their owner or consumer and restrict their visibility.
- Avoid nested scope functions or ambiguous `it` receivers; use a named local value or lambda parameter when meaning is not immediate.
- Use `let`, `run`, `apply`, `also`, and `with` according to their semantic purpose, not merely to shorten code.
