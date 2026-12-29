# R7: Web components, UI contracts and Storybook from Gradle

> **Everything in this note needs Node:** the Gradle Node plugin, npm, Vite, Storybook and the manifest analyzer. It follows the frontend choice in the blueprint's spec: web components with a generated UI contract and Storybook. The baseline without Node is at the end of this note, for comparison.

**Questions.** (a) How does the frontend toolchain run from Gradle? (b) What do Lit, the Custom Elements Manifest and Storybook give us, and can a build check that one slice uses another slice's component correctly? (c) How do we keep Node out of the Java build?

## R7a. Answer: Node from Gradle

Use the `com.github.node-gradle.node` plugin **7.1.0** with `download = true` and a pinned Node LTS (26.14.0 or 24.23.0, both 2026-11-30). It works on Gradle 9, but it is not fresh:
- Its last release was on 2024-09-27.
- It prints a deprecation warning that Gradle 10 turns into an error (node-gradle/gradle-node-plugin#352).
- `download = true` has an open configuration-cache problem in some builds (node-gradle/gradle-node-plugin#350).

The alternative, siouan's `frontend-gradle-plugin` 10.0.0 (2024-11-29), is just as old and breaks with isolated projects (siouan/frontend-gradle-plugin#291). Keep the plugin's use small and replaceable: one task per step, each with declared inputs and outputs.

Use one npm workspace at the root, with one `package.json` per slice UI and one lockfile. That means one install and one copy of Storybook and Vite, while each slice keeps its own scripts.

Built JavaScript goes into each slice UI's jar under `META-INF/resources/<slice>/`. Spring Boot serves that path without configuration, and the slice prefix keeps the jars from clashing.

**Cost:**
- Node itself is about 35 MB, downloaded once.
- Storybook 11 needs Node 22.12 or later.
- The size of `node_modules` is unmeasured and probably several hundred MB.
- Playwright Java runs on Node too: its 230 MB driver jar contains a Node runtime. So the Java browser tests use Node anyway, even in the no-Node baseline below.

## R7b. Answer: Lit, the manifest and Storybook

**The contract.** `@custom-elements-manifest/analyzer` 0.11.0 (`cem analyze --litelement`) writes each slice's UI contract to `custom-elements.json`. For each element it records:
- the tag name;
- attributes, properties and methods;
- events (name and type text);
- slots;
- CSS parts, custom properties and states.

**Storybook.** Storybook **11.0.2** (`@storybook/web-components-vite`) reads that same file through its `customElementsManifest` option, so its controls and docs show exactly the contract. The older `setCustomElementsManifest()` is deprecated.

**Component tests.** Storybook 11 removed the Storybook test runner, and its repository is archived. Component tests use the Vitest addon in browser mode (Vitest 5.1.2 with Playwright).

**Checking usage against another slice's manifest is young:**

| Tool | Checks | State |
|---|---|---|
| `@wc-toolkit/wctools validate` | Unknown elements, attributes and attribute values, read from the manifest; JUnit/SARIF output | 0.0.20 (2026-11-21), "alpha, experimental"; events not listed |
| `lit-analyzer` | Unknown tags, attributes, properties, events and slots in Lit templates | 2.0.3 (2024-01-09), weak upkeep; reads VS Code custom data, not the manifest |

The manifest format also has a limit: an event has only a name and a type as free text, so the shape of `event.detail` is not machine-checkable. Cover it with a TypeScript type exported by the producing slice, plus a component test in the consumer.

## R7c. Answer: keeping Node out of the Java build

Split every slice with a UI into two Gradle subprojects:
- **`:payment`** holds the Java code, the contracts and the generated classes. It has no Node plugin.
- **`:payment:ui`** holds the web components, Storybook and the build. It is the only place the Node plugin is applied, through its own convention plugin.

`:payment:ui` publishes two things: a jar with the built JavaScript, and its `custom-elements.json` as a Gradle artifact. `:checkout:ui` declares a dependency on payment's manifest, so its usage check runs against what payment published, not against payment's source. Only the `app` subproject (and the browser tests) puts the UI jars on its classpath.

The result:
- `./gradlew :payment:test` never touches Node.
- `./gradlew build` at the root still builds everything.
- Event classes are generated on the JVM (see R2), so the Java side stays Node-free.

## The no-Node baseline, for comparison

- Plain JavaScript web components, written by hand without a build step, served from each slice's `static/<slice>/` folder.
- No manifest, so no generated UI contract and no automatic check that `checkout` uses `payment`'s component correctly. The contract is a short written description, checked by hand and by the browser test.
- No Storybook. Components are tested only through the browser test.
- The Java build needs no Node. The browser tests still do, through Playwright's driver jar.

## Sources
- node-gradle: https://github.com/node-gradle/gradle-node-plugin (7.1.0 on the Gradle Plugin Portal, 2024-09-27); issues node-gradle/gradle-node-plugin#350, node-gradle/gradle-node-plugin#351, node-gradle/gradle-node-plugin#352
- siouan: https://siouan.github.io/frontend-gradle-plugin/; issue https://github.com/siouan/frontend-gradle-plugin/issues/291
- Node releases: https://nodejs.org/dist/index.json
- Spring Boot static content: https://docs.spring.io/spring-boot/reference/web/servlet.html (4.2.0)
- Manifest analyzer: https://custom-elements-manifest.open-wc.org/analyzer/getting-started/; schema: https://github.com/webcomponents/custom-elements-manifest/blob/main/schema.d.ts
- Storybook for web components (v11): https://storybook.js.org/docs/get-started/frameworks/web-components-vite; Vitest addon: https://storybook.js.org/docs/writing-tests/integrations/vitest-addon; migration notes: https://github.com/storybookjs/storybook/blob/next/MIGRATION.md
- Archived test runner: https://github.com/storybookjs/test-runner
- wctools: https://www.npmjs.com/package/@wc-toolkit/wctools; lit-analyzer: https://github.com/runem/lit-analyzer

## Open: only a try can tell
- Whether node-gradle 7.1.0 runs cleanly on Gradle 9.9.3 with the configuration cache.
- Whether `wctools validate` reads Lit templates in `.ts` files and fails on an unknown attribute of another slice's element.
- Whether `./gradlew :payment:test --dry-run` lists no npm task.
- How large `node_modules` and a cold install are on `ubuntu-latest`.
