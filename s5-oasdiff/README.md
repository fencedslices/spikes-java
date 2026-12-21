# s5: oasdiff on an OpenAPI 3.1 contract

## Question

Does oasdiff's GitHub Action catch a breaking change to an OpenAPI 3.1 contract in a pull request, and stay quiet for a compatible one?

## Where it comes from

Research note R5, "Contract compatibility checks before merge", in fencedslices/blueprint at `docs/research/r5-contract-compatibility.md` (research dated 2026-12-05). R5 recommends `oasdiff/oasdiff-action/breaking` for OpenAPI. It leaves one point open that only a try can settle: how oasdiff handles a contract that does not exist on main yet.

## What is here

- `base.yaml`: a small OpenAPI 3.1 checkout API with `POST /orders` and `GET /orders/{orderId}`. The order response has `orderId`, `status` and `total`.
- `compatible.yaml`: the same API plus an optional response field (`currency`) and a new optional query parameter (`include`).
- `breaking.yaml`: the same API with `total` removed from the response and the request field `note` made required.
- `breaking-31.yaml`: the same API with the OpenAPI 3.1 type array of `note` changed from `[string, 'null']` to `[integer, 'null']`.
- `.github/workflows/s5-oasdiff.yml`: three jobs, described below. This spike is a GitHub Actions workflow, not a Gradle build. It runs when a pull request touches it, once a week, and by hand.

## Versions tried, and why

- `oasdiff/oasdiff-action/breaking` v0.2.4 (2026-12-04), pinned by commit SHA. It is the latest release and the version R5 names. Its Docker image is built on `tufin/oasdiff:v1.42.0`.
- `actions/checkout` v7.0.1, the same pin the repo's main workflow uses.
- `review: false` on every call, so no spec is uploaded anywhere.

## The workflow

Each job ends with a step that checks what oasdiff reported. The action's `breaking` output holds only the summary line (for example `3 changes: 3 error, 0 warning, 0 info`, or `No breaking changes`); the full report goes to a file with `output-to-file`. A spec that fails to load also fails the action step, but reports nothing, so checking the report tells a caught break from a broken setup.

1. **compatible**: compares `base.yaml` with `compatible.yaml` using `fail-on: ERR`. The job passes only if the report is `No breaking changes`.
2. **breaking**: compares `base.yaml` with `breaking.yaml`, and `base.yaml` with `breaking-31.yaml`, using `fail-on: ERR` with `continue-on-error: true`. The job passes only if both steps failed and the report names each expected break.
3. **git-refs**: the git-ref form a blueprint would use (`base: origin/<base branch>:<path>`, `revision: HEAD:<path>`). It also compares `HEAD:base.yaml` with `HEAD:breaking.yaml` and checks that three errors are reported. It fetches only the tip of the base branch. It runs the guard below three times: for `base.yaml`, which is on `main`; for `not-on-main.yaml`, which never exists; and with a base branch that was not fetched (`no-such-branch`). It also runs the action once without the guard on the missing file.

## Results

Run on 2026-12-05 on GitHub-hosted `ubuntu-latest` (Ubuntu 26.04), twice: a first run, and a run with the guard. Both ran in the earlier private copy of this repository, so their logs are not public. The workflow runs again on every pull request that touches it, and weekly.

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

**Git-ref form** (`HEAD:s5-oasdiff/base.yaml` against `HEAD:s5-oasdiff/breaking.yaml`): the same three errors. In that first run the checkout had `fetch-depth: 0`. Since 2026-12-07 the workflow checks out with the default depth of 1 plus a shallow fetch of the base branch, and the git-refs job still runs this comparison and asserts the three breaks (step `refs-break`; run 47773198393: `git refs, base -> breaking: failure, 3 changes: 3 error, 0 warning, 0 info`). In a pull request, `HEAD` is the merge commit GitHub creates (`refs/pull/<n>/merge`).

### Re-run 2026-12-07: the checks now read oasdiff's report

Runs 47721192872 and 47721980846 on this repository (public), same versions. All three jobs passed.

- **compatible**: the `breaking` output was `No breaking changes`.
- **breaking**: the summary was `3 changes: 3 error, 0 warning, 0 info`, and the report file named the three breaks listed above.
- **OpenAPI 3.1 break** (`breaking-31.yaml`, `note` from `[string, 'null']` to `[integer, 'null']`): caught, summary `1 changes: 1 error, 0 warning, 0 info`:

```
##[error]in API POST /orders the `note` request property `type` changed from `string, null` to `integer, null`
```

- **Shallow fetch**: checkout with its default depth of 1 plus `git fetch --depth=1` of the base branch tip is enough; the action reads `origin/main:<path>` from that shallow repository.
- **git-refs**: for `base.yaml`, which is on `main`, the guard said `exists=true`, and the guarded git-ref comparison ran and reported `No breaking changes`. For `not-on-main.yaml` the guard said `exists=false` and printed its notice; the guarded step was `skipped`. The unguarded step failed on loading, with no report:

```
Error: failed to load base spec from "origin/main:s5-oasdiff/not-on-main.yaml": failed to load spec from git revision "origin/main:s5-oasdiff/not-on-main.yaml": fatal: path 's5-oasdiff/not-on-main.yaml' does not exist in 'origin/main'
```

- **Unfetched base branch** (run 47773198393 and later): with `BASE_REF=no-such-branch` the guard failed with `##[error]origin/no-such-branch was not fetched` and set no `exists` output, so the comparison is not silently skipped.

### 2. Did OpenAPI 3.1 parse without warnings? Yes, and a 3.1 type-array break is caught.

The specs use `openapi: 3.1.0` and a 3.1-only type array (`type: [string, 'null']`). CI checks that 3.1 loads and that a 3.1 break is caught (the summaries and report texts above). That the oasdiff steps printed no parser warning is a **manual try** (2026-12-05 and 2026-12-07, by reading the logs); no step fails on a warning. The only warning in the logs comes from the Docker build of the action image (`LegacyKeyValueFormat` in the action's own Dockerfile), which has nothing to do with the specs.

### 3. What happens when the base file does not exist on the base branch? The step fails.

When the PR that added this spike ran, `s5-oasdiff/base.yaml` was new, so it did not exist on `main`. The unguarded blueprint form failed with:

```
Error: failed to load base spec from "origin/main:s5-oasdiff/base.yaml": failed to load spec from git revision "origin/main:s5-oasdiff/base.yaml": fatal: path 's5-oasdiff/base.yaml' exists on disk, but not in 'origin/main'
```

The step's outcome is `failure`, the same outcome a real break produces. With `fail-on: ERR` and no guard, the first pull request of every new slice contract would be blocked.

**What a blueprint workflow should do:** fetch the base branch, check that it was fetched, then check whether the contract exists on it, and run the action only when it does. A missing base branch is an error, not a reason to skip the check. The base branch name comes in through an environment variable, not as `${{ }}` inside the script:

```yaml
env:
  BASE_REF: ${{ github.base_ref || 'main' }}
steps:
  - uses: actions/checkout@<sha> # v7.0.1
  - run: git fetch --no-tags --depth=1 origin "+refs/heads/$BASE_REF:refs/remotes/origin/$BASE_REF"
  - id: guard
    env:
      CONTRACT: <path>
    run: |
      git rev-parse --verify --quiet "origin/$BASE_REF^{commit}" > /dev/null \
        || { echo "::error::origin/$BASE_REF was not fetched"; exit 1; }
      if git cat-file -e "origin/$BASE_REF:$CONTRACT" 2> /dev/null; then
        echo "exists=true" >> "$GITHUB_OUTPUT"
      else
        echo "exists=false" >> "$GITHUB_OUTPUT"
        echo "::notice::$CONTRACT is new in this pull request; nothing to compare against"
      fi
  - if: steps.guard.outputs.exists == 'true'
    uses: oasdiff/oasdiff-action/breaking@<sha> # v0.2.4
    with: { base: "origin/${{ env.BASE_REF }}:<path>", revision: "HEAD:<path>", fail-on: ERR, review: false }
```

In the second run the guard printed the notice, the guarded action step was `skipped`, and the job stayed green. CI now checks the same case on every run with `not-on-main.yaml` (see the re-run above). Do not use `continue-on-error` to get past a missing base: it would also let real breaks through.

### 4. How long does it take?

**Manual try**: read from the step times of the runs on 2026-12-05 and 2026-12-07. Timings vary per runner, so no check asserts them.

- The oasdiff comparison itself: under 1 second per call (step start and end fall within the same second or one second apart).
- Building the action's Docker image (on `tufin/oasdiff:v1.42.0`) happens once per job: 3 to 6 seconds.
- Whole job, including checkout: 8 to 14 seconds.

## Other observations

- With `review: false` and only `contents: read`, the action posted no comment on the pull request. **Manual try** (2026-12-05, on the pull request that added this spike in the earlier private copy; the workflow has no write permission, so it cannot comment). Its `##[error]` lines still appear as check-run annotations with level `failure`.
- A compatible change shows no message in the log; success shows as a green step. The action's `breaking` output still says `No breaking changes`, which the compatible job checks.

## Licences

As each source states it, checked on 2026-12-22 at the versions above:

- `oasdiff/oasdiff-action` v0.2.4: Apache License 2.0 (`LICENSE` at the pinned commit).
- oasdiff v1.42.0, the program in the `tufin/oasdiff:v1.42.0` image: Apache License 2.0 (`LICENSE` at tag `v1.42.0`).
- The 33 Go modules in oasdiff's `go.mod` at `v1.42.0`, direct and indirect, some used only by its tests: each is under MIT, Apache License 2.0 or BSD 3-Clause, as its own `LICENSE` states. `go.yaml.in/yaml/v3` is under both MIT and Apache License 2.0.
- The image: oasdiff's `Dockerfile` builds it on `alpine:3` and adds `git`; the action's `Dockerfile` adds `curl` and `jq`. Alpine's package files state `git` GPL-2.0-only, `curl` curl, `jq` MIT, and for the base `busybox` GPL-2.0-only and `musl` MIT. They run as separate programs inside CI, and nothing is distributed. The other Alpine base packages are not listed one by one.

## What sends data

Looked at in the action's `breaking/entrypoint.sh` at the pinned commit and in oasdiff's source at `v1.42.0`, on 2026-12-22:

- With `review` at its default, `true`, the action runs oasdiff with `--open`, which encrypts the comparison and uploads it to oasdiff.com. The action then posts the link as a pull-request comment and sends oasdiff.com one event saying how the link was delivered.
- With `oasdiff-token` set, the action uploads a review to oasdiff.com instead.
- oasdiff itself makes a network call only for `--open`.

Every call in this spike sets `review: false` and no `oasdiff-token`, so none of this runs. Building the action's image downloads the base image and the Alpine packages; it sends nothing.

## Taking it over

**Tools.** `oasdiff/oasdiff-action/breaking` v0.2.4, pinned by commit `4f50425ca28af94d3ece0bd23d5a59bc321eacd8`; its image is built on `tufin/oasdiff:v1.42.0`. `actions/checkout` v7.0.1. Nothing to install: the action is a Docker container action, so it runs on a GitHub-hosted Linux runner.

**Setup.**

1. Give the workflow `permissions: contents: read` and nothing more.
2. Check out at the default depth. Do not set `fetch-depth: 0`: a shallow fetch of the base branch tip is all the git-ref form needs.
3. Run the guard, then the action with `base: origin/<base branch>:<path>`, `revision: HEAD:<path>`, `fail-on: ERR` and `review: false`.

Copy the steps from [What a blueprint workflow should do](#3-what-happens-when-the-base-file-does-not-exist-on-the-base-branch-the-step-fails). The job `git-refs` in [the spike's workflow](../.github/workflows/s5-oasdiff.yml) runs them as they are. For a minimal contract and a break, use [`base.yaml`](base.yaml) and [`breaking.yaml`](breaking.yaml).

**Traps.**

- `review` defaults to `true`, which uploads the specs and sends an event (see [What sends data](#what-sends-data)). Set `review: false` on every call and leave `oasdiff-token` unset.
- A contract that is not on the base branch yet fails the step, the same outcome as a real break. Use the guard. Never use `continue-on-error` to get past it: real breaks would pass too.
- A base branch that was not fetched must fail the guard, not skip the check.
- Pass the base branch name in through `env`, never as `${{ }}` inside a `run` script.
- A spec that fails to load also fails the step, but reports nothing. To tell the two apart, check the `breaking` output (the summary line only) or the full report from `output-to-file`.
- oasdiff follows a `$ref` into a shared schema in the same file, so a change to that schema is reported on every operation that uses it. A `$ref` to another file is refused: the action passes `--allow-external-refs=false` by default.
- In a pull request, `HEAD` is the merge commit GitHub creates, so the contract is compared with the merged result.
- A compatible change prints nothing. A green step is the only sign.
- The action builds its image in every job, in 3 to 6 seconds. The image is pulled by tag (`tufin/oasdiff:v1.42.0`, on `alpine:3`), not by digest, so its contents can change under the same pinned commit.

**Not covered.**

- A contract split over several files, and `allow-external-refs: true`.
- `fail-on: WARN`, `err-ignore`, `warn-ignore` and the deprecation settings.
- Several contracts in one job, and composed mode.
- AsyncAPI documents and event schemas: oasdiff reads OpenAPI only.
- Runners other than GitHub-hosted Linux.
- Breaks other than the ones tried: a removed required response property, a request property made required, and a type change in a 3.1 type array.
- Parser warnings: no step fails on one; they were checked by reading the logs.
