# Git Rules

- Do not stage, commit, push, create a branch, or open a pull request unless the user explicitly requests it.
- Keep repository-finalizing Git actions in the main thread.
- When a commit is requested, write the commit message in Korean.
- Prefer `type(scope if useful): summary`, using a concrete scope such as `home`, `navigation`, `settings`, or `i18n` when helpful.
- For a commit containing multiple grouped changes, add one contiguous block of flat bullet lines after the title with no blank lines between bullets.
- Do not require bullet lines for a genuinely small single-purpose commit.

Example:

```text
feat(home): 홈 화면 상태와 데이터 흐름 정리
- 홈 집계와 최근 활동 로딩 책임을 정리
- 관련 회귀 테스트와 문서를 갱신
```
