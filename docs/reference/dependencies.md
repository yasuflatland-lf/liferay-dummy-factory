# Dependency reference

Where every version is pinned, and the constraints between pins that tooling cannot see. Versions themselves are **not** repeated in documentation — read them from the files below.

## Where versions live

| What | File |
|---|---|
| Liferay product, target platform (and therefore the Docker image and `release.dxp.api`) | `gradle.properties` (`liferay.workspace.product`, `liferay.workspace.target.platform.version`) |
| Liferay Workspace Gradle plugin | `settings.gradle` |
| Gradle | `gradle/wrapper/gradle-wrapper.properties` |
| Spock, Groovy, Playwright (Java), JaCoCo | `gradle.properties` (`test.*`) |
| Other Java libraries (Datafaker, JUnit, log4j, logback, commons-configuration, commons-net) | `modules/liferay-dummy-factory/build.gradle`, `integration-test/build.gradle` |
| Java, Node, Yarn for local shells | `mise.toml` |
| Java / Node in CI | `.github/workflows/*.yml` |
| JS dependencies | `modules/liferay-dummy-factory/package.json` (+ root `package.json` `resolutions`), locked in `yarn.lock` |
| Automated update policy | `renovate.json` |

Java levels: the bundle compiles for Java 17 (`modules/liferay-dummy-factory/build.gradle`); the integration tests and the build itself run on JDK 21.

## Package manager

Yarn only. Use Yarn classic, pinned in `mise.toml`, to install dependencies and run package scripts, even if a newer Yarn is on PATH. `yarn.lock` uses the classic format. A newer Yarn stops every script before it starts with the error `This package doesn't seem to be present in your lockfile`. The message suggests running `yarn install`. Do not run that command with the newer Yarn. `package-lock.json` is git-ignored and must never be committed. Never hand-edit `yarn.lock`: resolve a conflict by taking one side wholesale, then run `yarn install` and the tests.

## Renovate guard-rails

`renovate.json` automerges minor/patch updates after a 7-day minimum release age, and holds these back on purpose (each rule carries its reason):

| Package | Held at | Reason |
|---|---|---|
| Gradle wrapper | `< 8.6` | Newer Gradle breaks the Liferay Gradle plugins |
| `typescript` | `< 7` | TypeScript 7 (native compiler) not adopted yet |
| Yarn | `1.x` | Newer Yarn cannot run scripts with the classic lockfile format |
| `@types/react` / `@types/react-dom` | grouped, no automerge | A grouped PR can update only one package in the [lockstep pair](#lockstep-pairs) |
| Groovy and Spock | Groovy major matches Spock's `-groovy-N.0` suffix | Gradle selects the highest Groovy version. It silently upgrades a lower pin to the version Spock requests. If the pin specifies a higher major, Spock fails during `compileTestGroovy` with `IncompatibleGroovyVersionException`. |
| Liferay Workspace plugin | no automerge | Must be bumped together with the target platform |
| `prettier` | no Renovate updates (bump by hand) | Must match the exact dependency of `@liferay/prettier-plugin` |
| `@liferay/prettier-plugin` | no automerge | If its exact `prettier` dependency changes, the CLI pin must change in the same commit |

## Constraints between pins

### Exact versions for the Node-sensitive toolchain

`vite`, `vitest`, `@vitest/coverage-v8`, `@vitejs/plugin-react`, `jsdom`, `esbuild` and `typescript` are pinned **exactly** (no `^`/`~`). A caret range silently resolves to a newer minor whose Node engine floor may exceed the CI Node version. Engine mismatches do not necessarily fail installation, so they surface later — e.g. jsdom 30 on Node 20 killed every Vitest worker with `webidl.util.markAsUncloneable is not a function`. Treat any failure right after a bump as a pinning regression first. Origin of the rule: [ADR-0005](../adr/0005-node-vitest-version-pinning.md).

### Lockstep pairs

| Pair | Why |
|---|---|
| Groovy ↔ Spock suffix | When changing the Groovy major, update `test.groovy.version` and `test.spock.version` in `gradle.properties`. In the same commit, change both occurrences of the major in the Groovy and Spock rule's `allowedVersions` regex in `renovate.json`. See [Renovate guard-rails](#renovate-guard-rails) |
| `@types/node` ↔ Node in `mise.toml` | Match the major so TypeScript checks against the Node APIs available to the tests |
| `vitest` ↔ `@vitest/coverage-v8` | Exact peer dependency; a lone `vitest` bump installs with only a warning and then `vitest run --coverage` fails in CI |
| module `vite` ↔ root `package.json` `resolutions.vite` | The resolution collapses every transitive `vite` request onto one copy. A nested second copy once pulled in a third `esbuild` line whose post-install check failed (`Expected "0.27.7" but got "0.28.1"`) |
| `@types/react` ↔ `@types/react-dom` | Use the highest patch published for **both**; skew silently corrupts types such as `ReactNode` |
| `react` ↔ `react-dom` | Same version |
| `prettier` ↔ `@liferay/prettier-plugin` | See [Formatter](#formatter) |
| Playwright Java (`test.playwright.version`) ↔ Maven Central | Confirm the POM exists before bumping ([how](playwright.md#basics)) |

### TypeScript

`yarn typecheck` checks the sources and tests without emitting files. esbuild and Vitest only strip types.

The esbuild banner in `modules/liferay-dummy-factory/scripts/build.mjs` imports React from Liferay for the whole bundle. `allowUmdGlobalAccess` lets JSX use React without a separate import in each module. `"types": ["node"]` loads Node globals for the tests and excludes unrelated ambient types. Browser sources share the same `tsconfig.json`, so TypeScript also accepts Node-only globals like `Buffer` there.

`tsconfig.json` leaves `typeRoots` unset because Yarn hoists `@types` to the repository root.

TypeScript 6 rejects `moduleResolution: "node"` and `baseUrl`; `tsconfig.json` uses `moduleResolution: "bundler"` without `baseUrl`.

### Formatter

Prettier and `@liferay/prettier-plugin` are pinned exactly in the module's `package.json`. Keep the CLI's Prettier pin equal to the plugin's exact dependency so they share one copy. After changing either pin, run `yarn checkFormat` with [Yarn classic](#package-manager). A mismatch fails every file with `Cannot read properties of undefined (reading 'comments')`. The module's `.prettierrc.js` mirrors liferay-portal's [modules/.prettierrc.js](https://github.com/liferay/liferay-portal/blob/master/modules/.prettierrc.js), with a two-space override for `package.json`. The plugin adds Liferay's comment spacing and block-statement newline rules; `.prettierignore` excludes build output, dependencies, coverage, generated files and non-frontend languages. Formatting commands and scope are in the [development guide](../guides/development.md#format).

## Upgrading the Liferay target

1. Change `liferay.workspace.product` and `liferay.workspace.target.platform.version` in `gradle.properties` together. Check whether the Workspace plugin in `settings.gradle` needs a matching bump.
2. `./gradlew :modules:liferay-dummy-factory:jar` — signature changes appear as compile errors; record each one in [`liferay-dxp-api.md`](liferay-dxp-api.md).
3. `./gradlew removeDockerContainer` and run the full integration suite against the new image.
4. Search the docs for the old version string and update the [compatibility table](../../README.md#compatibility).
