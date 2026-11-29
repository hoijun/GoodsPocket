# Workflow Rules

## Source of Truth

- Follow explicit user requirements and the root `AGENTS.md` first.
- Follow the approved task-specific specification or design document for the feature being changed.
- Treat current code and tests as evidence of existing behavior, not automatically as the desired architecture.
- When documentation, tests, and implementation disagree, report the conflict before making a broad change.
- Update relevant architecture or behavior documentation when a change makes it inaccurate.
- Do not revive routes, screens, or architecture described only in stale documentation without confirming current usage.

## Instruction Maintenance

- Keep the root `AGENTS.md` as a concise router and repository-wide guardrail summary.
- Add rules only for recurring mistakes or durable project constraints.
- Put specialized guidance in the closest applicable rule document or nested `AGENTS.md`.
- Keep one-off task details, temporary plans, generated prompts, and personal preferences out of repository instructions.

## Worktree Safety and Scope

- Treat existing modified and untracked files as user-owned work.
- Do not revert, overwrite, delete, or reformat unrelated user changes.
- Modify only files related to the requested task.
- If requested work overlaps existing changes, preserve them and report conflicts that cannot be resolved safely.
- Do not expand a focused task into unrelated cleanup or repository-wide migration.
- Do not edit generated KSP, SQLDelight, Compose resource, or other generated output directly.

## Subagents

- Use subagents when work splits into at least two independent scopes and parallel execution is likely to save time.
- Prefer subagents for large read-heavy exploration, independent reviews, and test-failure triage.
- Do not delegate small tasks when coordination overhead is greater than the expected benefit.
- Avoid parallel write-heavy work unless file ownership is clearly separated.
- Keep final synthesis, shared-file integration, and repository-finalizing Git actions in the main thread.

For Git actions, read [Git Rules](git.md).
