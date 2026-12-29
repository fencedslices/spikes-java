# R5: Contract compatibility checks before merge

**Question.** How do we check, before a merge, that a change to an OpenAPI or event contract does not break its consumers?

## Answer

**OpenAPI:** use oasdiff through its own GitHub Action, `oasdiff/oasdiff-action/breaking` (v0.2.4, 2026-12-04).
- It reads both versions straight from git, for example `base: origin/main:checkout/src/main/openapi/api.yaml` and `revision: HEAD:…`.
- It supports OpenAPI 3.1.
- Set `review: false` so no spec leaves CI.
- The JVM alternative, openapi-diff 2.1.7, does not support OpenAPI 3.1 yet.

**Events:** no mature JVM checker exists.
- `asyncapi diff OLD NEW -t breaking` from the AsyncAPI CLI handles AsyncAPI 3, but it runs on Node or as a GitHub Action.
- Add a plain JUnit "golden payload" test: sample JSON from the last released event still deserializes into the current class.

**This matters even in-process.** Spring Modulith's publication registry stores each event as JSON and can republish it after a restart. An incompatible change to an event class can fail on rows written by the previous version.

## Options compared

| Tool | Runs as | Contracts | Compare with main |
|---|---|---|---|
| oasdiff + oasdiff-action | Go binary, Docker, GitHub Action | OpenAPI 3.0, 3.1 | `origin/main:path` built in; levels ERR/WARN/INFO; `fail-on` |
| openapi-diff (OpenAPITools) | Java CLI, Maven plugin, Docker | OpenAPI 3.0 only | Fetch the base file with `git show` first |
| `asyncapi diff` | Node, GitHub Action | AsyncAPI 2 and 3 | Fetch the base file with `git show` first |
| JUnit golden-payload test | Plain JVM test | Event JSON samples | Samples committed per event |

## Sources

- oasdiff action: https://github.com/oasdiff/oasdiff-action (v0.2.4, 2026-12-04); OpenAPI 3.1 support: https://github.com/oasdiff/oasdiff/blob/main/docs/OPENAPI-31.md
- openapi-diff: https://github.com/OpenAPITools/openapi-diff (2.1.7, 2026-01-26); OpenAPI 3.1 work started in OpenAPITools/openapi-diff issues 947 to 953 (2026-11)
- AsyncAPI diff with v3 support: https://github.com/asyncapi/diff/releases/tag/v0.5.0; CLI usage: https://github.com/asyncapi/cli/blob/master/docs/usage.md
- Serialized events in the registry: https://docs.spring.io/spring-modulith/reference/events.html (2.2.0)

## Open: only a try can tell

- Whether `asyncapi diff` classifies changes inside payload schemas as breaking, or leaves them unclassified.
- How oasdiff handles a slice whose contract does not exist on main yet (its first pull request).

## Choices

oasdiff's GitHub Action for OpenAPI in CI, plus a JUnit test with synthetic sample events, committed per event. oasdiff supports OpenAPI 3.1. Neither recommended checker is a JVM tool: oasdiff is a Go binary run through its GitHub Action, and `asyncapi diff` runs on Node or as a GitHub Action. The JVM-only baseline is openapi-diff (OpenAPI 3.0 only, so the contracts would be written in 3.0.3) plus the JUnit golden-payload test for events.
