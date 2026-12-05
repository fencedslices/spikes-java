# s5: oasdiff on an OpenAPI 3.1 contract

## Question

Does oasdiff's GitHub Action catch a breaking change to an OpenAPI 3.1 contract in a pull request, and stay quiet for a compatible one?

## Where it comes from

Research note R5, "Contract compatibility checks before merge", in fencedslices/blueprint at `docs/research/r5-contract-compatibility.md` (research dated 2026-12-05). R5 recommends `oasdiff/oasdiff-action/breaking` for OpenAPI. It leaves one point open that only a try can settle: how oasdiff handles a contract that does not exist on main yet.

## What is here

- `base.yaml`: a small OpenAPI 3.1 checkout API with `POST /orders` and `GET /orders/{orderId}`. The order response has `orderId`, `status` and `total`.
- `compatible.yaml`: the same API plus an optional response field (`currency`) and a new optional query parameter (`include`).
- `breaking.yaml`: the same API with `total` removed from the response and the request field `note` made required.
- `.github/workflows/s5-oasdiff.yml`: three jobs, described below.

## Versions tried, and why

- `oasdiff/oasdiff-action/breaking` v0.2.4 (2026-12-04), pinned by commit SHA. It is the latest release and the version R5 names. Its Docker image is built on `tufin/oasdiff:v1.42.0`.
- `actions/checkout` v7.0.1, the same pin the repo's main workflow uses.
- `review: false` on every call, so no spec is uploaded anywhere.

## The workflow

1. **compatible**: compares `base.yaml` with `compatible.yaml` using `fail-on: ERR`. The job should pass.
2. **breaking**: compares `base.yaml` with `breaking.yaml` using `fail-on: ERR`, with `continue-on-error: true` on that step. The next step fails the job unless the comparison failed, so the job passes only when the break is caught.
3. **git-refs**: checks out with `fetch-depth: 0` and uses the git-ref form a blueprint would use. It contains:
   - the unguarded blueprint form, `base: origin/${{ github.base_ref }}:s5-oasdiff/base.yaml` and `revision: HEAD:s5-oasdiff/base.yaml`. In this PR the file does not exist on `main` yet.
   - the same git-ref form with refs that do exist (`HEAD:…/base.yaml` against `HEAD:…/breaking.yaml`). The job passes only if this catches the break.
   - a guard step that runs `git cat-file -e origin/<base>:<path>`, followed by the blueprint form again with `if: steps.guard.outputs.exists == 'true'`.

## Results

Run on 2026-12-05 on GitHub-hosted `ubuntu-latest` (Ubuntu 26.04), twice: a first run, and a run with the guard. Both ran in the earlier private copy of this repository, so their logs are not public. The workflow runs again on every pull request here.

All three jobs passed in both runs, so each case behaved as expected.

### 1. Does it catch the break and stay quiet for the compatible change? Yes.

**Compatible** (added optional response field `currency` and optional query parameter `include`): the step succeeded and printed nothing after its own invocation line. There was no error, no warning and no annotation:

```
running oasdiff breaking... base: s5-oasdiff/base.yaml, revision: s5-oasdiff/compatible.yaml, fail_on: ERR, ...
flags:  --allow-external-refs=false --composed=false
```

**Breaking** (removed `total`, made the request field `note` required): the step failed. Each break appears as an `##[error]` line, which GitHub turns into an annotation on the PR:

```
##[error]in API POST /orders the request property `note` became required
##[error]in API POST /orders removed the required property `total` from the response with the `201` status
##[error]in API GET /orders/{orderId} removed the required property `total` from the response with the `200` status
```

oasdiff follows the `$ref` to the shared `Order` schema, so the removed `total` is reported on both operations that return it.

**Git-ref form** (`HEAD:s5-oasdiff/base.yaml` against `HEAD:s5-oasdiff/breaking.yaml`): the same three errors. The action reads files from git inside its container without extra setup once the checkout has `fetch-depth: 0`. In a pull request, `HEAD` is the merge commit GitHub creates (`refs/pull/4/merge`).

### 2. Did OpenAPI 3.1 parse without warnings? Yes.

The specs use `openapi: 3.1.0` and a 3.1-only type array (`type: [string, 'null']`). The oasdiff steps printed no parser warning or error. The only warning in the logs comes from the Docker build of the action image (`LegacyKeyValueFormat` in the action's own Dockerfile), which has nothing to do with the specs.

### 3. What happens when the base file does not exist on the base branch? The step fails.

In this PR `s5-oasdiff/base.yaml` is new, so it does not exist on `main`. The unguarded blueprint form failed with:

```
Error: failed to load base spec from "origin/main:s5-oasdiff/base.yaml": failed to load spec from git revision "origin/main:s5-oasdiff/base.yaml": fatal: path 's5-oasdiff/base.yaml' exists on disk, but not in 'origin/main'
```

The step's outcome is `failure`, the same outcome a real break produces. With `fail-on: ERR` and no guard, the first pull request of every new slice contract would be blocked.

**What a blueprint workflow should do:** add one shell step that checks whether the contract exists on the base branch, and run the action only when it does:

```yaml
- id: guard
  run: |
    if git cat-file -e "origin/${{ github.base_ref }}:<path>"; then
      echo "exists=true" >> "$GITHUB_OUTPUT"
    else
      echo "exists=false" >> "$GITHUB_OUTPUT"
      echo "::notice::<path> is new in this pull request; nothing to compare against"
    fi
- if: steps.guard.outputs.exists == 'true'
  uses: oasdiff/oasdiff-action/breaking@<sha> # v0.2.4
  with: { base: "origin/${{ github.base_ref }}:<path>", revision: "HEAD:<path>", fail-on: ERR, review: false }
```

In the second run the guard printed the notice, the guarded action step was `skipped`, and the job stayed green. Do not use `continue-on-error` to get past a missing base: it would also let real breaks through.

### 4. How long does it take?

- The oasdiff comparison itself: under 1 second per call (step start and end fall within the same second or one second apart).
- Building the action's Docker image (on `tufin/oasdiff:v1.42.0`) happens once per job: 3 to 5 seconds.
- Whole job, including checkout: 8 to 13 seconds.

## Other observations

- With `review: false` and only `contents: read`, the action posted no comment on the PR (the PR has 0 comments). Its `##[error]` lines still appear as check-run annotations with level `failure`.
- A compatible change gives no positive message such as "no breaking changes". Success shows only as a green step.
