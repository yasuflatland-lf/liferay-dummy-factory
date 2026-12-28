# Frontend architecture

The React UI that runs inside the Control Panel portlet. Coding rules for this area are in [`src/main/resources/AGENTS.md`](../../modules/liferay-dummy-factory/src/main/resources/AGENTS.md); unit-test specifics are in [`reference/vitest.md`](../reference/vitest.md).

## Build: esbuild for the bundle, Vitest for tests

The TypeScript files in `src/main/resources/META-INF/resources/js/` omit `import React`. Production uses the classic JSX transform. The banner in `modules/liferay-dummy-factory/scripts/build.mjs` imports React for the bundle. Only Vitest uses the automatic JSX runtime through `@vitejs/plugin-react`.

| Purpose | Tool | Entry |
|---|---|---|
| Production bundle | esbuild via `build.mjs` | `yarn build` (run by the Workspace build) |
| Unit tests | Vitest + jsdom | `yarn test` |

`build.mjs` produces what Liferay's loader expects: an ESM bundle at `__liferay__/index.js` with `react`/`react-dom` redirected to the portal's shared copies, an AMD bridge `index.js` that calls `Liferay.Loader.define()`, and `package.json` / `manifest.json` (`{esModule: true, useESM: true}`). `bnd.bnd` `-includeresource` copies these into the JAR. The entry point comes from `modules/liferay-dummy-factory/node-scripts.config.js`, which the custom build reads directly.

The two toolchains are deliberately not unified: the bundle must be AMD-compatible for Liferay's loader, while tests only evaluate ESM in jsdom. Moving the bundle to Vite would mean re-implementing the AMD bridge as Vite plugins. Formatting uses Prettier with the Liferay plugin ([configuration](../reference/dependencies.md#formatter)) via `format` / `checkFormat` ([ADR-0012](../adr/0012-replace-npm-scripts-format-with-prettier.md)). Why not `@liferay/npm-scripts` for the build: [ADR-0006](../adr/0006-custom-esbuild-over-npm-scripts.md).

Consequences: no content-hashed filenames, no watch mode / HMR (rebuild the JAR and redeploy), and only `react`/`react-dom` are externalized — importing another portal-global package requires extending the esbuild plugin.

## App structure

| Path | Role |
|---|---|
| `App.tsx` | Manages the **Create entities** and **Workflow JSON** tabs and tracks visited entities |
| `config/constants.ts` | `ENTITY_TYPES`, `APP_TABS`, `MAX_COUNT` |
| `config/entities.ts` | One `EntityFormConfig` per entity: fields, labels, endpoints |
| `components/EntityForm.tsx` | Renders a form from its config, derives `data-testid`s, submits |
| `components/FormField.tsx`, `DynamicSelect.tsx`, `FileUploadArea.tsx` | Field widgets |
| `components/ResultAlert.tsx`, `ProgressBar.tsx` | Result and progress display |
| `components/WorkflowJsonEditor.tsx` and `WorkflowJson*` | Workflow JSON tab |
| `hooks/` | `useFormState`, `useFormVisibility`, `useApiData`, `useProgress`, `useRunningEntities`, `useRunningEntitiesState` |
| `utils/api.ts` | Transport (`postResource`, `postJsonResource`, `parseResponse`) |
| `utils/workflowJsonSchema.ts`, `workflowJsonWorkspace.ts` | Schema loading / Ajv validation, sample workflows |

### Server communication

- Entity forms post to the resource URLs that `view.jsp` passes in `actionResourceURLs`, with `credentials: 'include'`. GET sends parameters in the query string; POST sends `application/x-www-form-urlencoded` with the JSON payload in a `data` parameter.
- Workflow actions post JSON to `/o/ldf-workflow/*`. Every `fetch` to a Liferay `/o/<app>/…` JAX-RS path must send **both** `credentials: 'include'` and `headers: {'x-csrf-token': Liferay.authToken}` (or `?p_auth=`). With the session cookie alone, PortalRealm returns 401. The schema fetch then fails. See the [Workflow JSON tab](#workflow-json-tab) for how the editor recovers. `test/js/utils/workflowJsonSchema.test.ts` locks both options.
- For non-2xx responses, `parseResponse` returns nonblank string messages from `errors[].message`, joined by newlines, or `Server error: <status>` if the body is empty, non-JSON or has no usable messages. For successful HTTP responses, it treats the payload as failed when `data.success === false || data.error` — both checks, because the two fields are independent. A payload failure passes the full payload through (`ApiResponse<T>` failure carries `data?: T`) so partial batches can be rendered without another request.

### Form field dependencies

`FieldDefinition` has exactly three ways for one field to react to another. Pick one per constraint; do not add a fourth.

| Property | Kind | Behaviour | Example |
|---|---|---|---|
| `dependsOn: {field, paramName}` | data | `DynamicSelect` sends no request until the parent has a value. It then fetches options from `/ldf/data` with that value as a parameter. | categories filtered by the selected site |
| `visibleWhen: {field, value}` | existence | Field is removed from the DOM unless the control matches | structure id only when `createContentsType === '2'` |
| `disabledWhen: {field, value}` | interactivity | Field stays but is disabled when the control matches | Enabling `fakerEnable` disables `body` |

When a field's value changes, `useFormState` clears the values and errors of all fields that depend on it through `dependsOn`, directly or indirectly. If a dependent has a `defaultValue`, the hook resets its value to `String(defaultValue)`. Setting the same value again changes nothing, including the field's own error.

Do not combine `visibleWhen` and `disabledWhen` on the same trigger: if a field is meaningless in a state, hide it; if it is meaningful but locked, disable it.

A field without a data source can also declare `dependsOn` when its value depends on the parent. Example: document uploads belong to the selected site.

Checkbox state is a **string**: `FormField` calls `onChange(name, String(e.target.checked))`, so `formData.fakerEnable` is `'true'`/`'false'`. `isFieldDisabled` compares with `String(...)` on both sides, so configs may write `value: true`; any new comparator must survive the same round-trip.

### Switching entities and tabs

Each form mounts on its first visit. Switching entities or tabs hides the form but keeps it mounted, so inputs, progress and results survive the switch. Controls use entity-specific test IDs as HTML IDs so labels target the right fields. Only one form has a file field, so `FileUploadArea` keeps the fixed ID `ldf-file-upload-area`.

`App` holds the set of running entities in `RunningEntitiesContext`. Each form sets its flag while submitting and clears it when the run ends or the form unmounts. The selector shows **Running** beside each flagged entity.

`useFormVisibility` reports whether the form is selected on the active **Create Entities** tab. Hidden forms keep polling for progress. Dynamic selects stay idle while hidden. On return, they fetch fresh options and keep the selected values. This also retries failed requests. Dependent selects still wait for a parent value. Success alerts get a full five seconds each time the form becomes visible. Reloading the page clears all form state.

### Entity form submission and uploads

`EntityForm` clears the previous result and validates only visible, enabled fields. It sends only visible fields, including disabled ones. It omits untouched fields without a default except for file fields and locale multiselects. Locale multiselects always send an array of language IDs, even when empty. Numeric multiselects send an array of numeric IDs or an empty string when the selection is empty.

Each submission uses a fresh [`progressId`](backend.md#resource-commands) for both the POST and its progress polls. The alert shows the per-site breakdown even on failure, with a warning for partial results.

A file field stores names as a JSON-encoded string array or an empty string when no files are selected. The form always sends an [array](backend.md#resource-commands), even when empty.

Pending uploads block submission. Each completed upload appends its name to the latest list. Every site change abandons all selections in progress, even if the user switches back. These selections no longer block submission. The form discards their upload results and skips their remaining files. Once the batch has run (success or a failure with a numeric `requested`), the form removes only the submitted names. It keeps files added during the batch and retains the whole list on a plain error.

### `data-testid` contract

Interactive elements carry mechanically derived ids so Playwright never selects by text. The full contract is in [`reference/test-ids.md`](../reference/test-ids.md).

## i18n: two resolution paths

All display text goes through `Liferay.Language.get(key)`, with keys in `src/main/resources/content/Language.properties`. When a key is missing, `Liferay.Language.get` returns **the key itself** — no warning, no error, the raw kebab-case key appears in the UI. Because the bundle is a custom ESM build, keys reach the browser by two mechanisms:

1. **Serve-time replacement.** Liferay's `LanguageUtil.process()` rewrites `Liferay.Language.get('string-literal')` in served JS. Module keys are only visible to it because `LDFResourceBundleLoader` is registered as a `ResourceBundleLoader` and `bnd.bnd` declares `Provide-Capability: liferay.resource.bundle`. Without that registration, a literal call is replaced by the key.
2. **Runtime cache.** Calls with a variable argument (`Liferay.Language.get(field.label)`) are not matched by the rewrite. For those, `view.jsp` copies `portletConfig.getResourceBundle(locale)` into `Liferay.Language._cache` before rendering the React component. Use `portletConfig.getResourceBundle(locale)`, not `LanguageUtil.get(locale, key)` — the latter only sees portal-global bundles.

Practical rule: prefer passing keys through variables (the entity configs do); a literal is safe only because the `ResourceBundleLoader` is registered. Add the `Language.properties` entry in the same commit as the `Liferay.Language.get` call. Test-side consequences: [vitest.md](../reference/vitest.md#i18n-in-unit-tests) and [playwright.md](../reference/playwright.md#assert-on-resolved-text-never-on-keys).

## Workflow JSON tab

The editor is a thin client of the server contract ([workflow-api](../reference/workflow-api.md)). It mounts when the user first opens the Workflow JSON tab. Switching tabs hides the editor but keeps it mounted. A running execution and its result survive tab changes. Reloading the page loses that state.

- **Schema comes from the server.** `GET /o/ldf-workflow/schema` is fetched on mount and compiled with Ajv (`import Ajv2020 from 'ajv/dist/2020'` — the default `ajv` export does not know draft 2020-12). There is no static schema file. The client caches only successful loads. If the fetch fails, the editor shows a "Schema is unavailable" alert and logs the error to the console. Plan and Execute stay disabled. Load sample still works. A non-empty edit or a sample load retries the fetch, even when the user loads the same sample again. A successful retry clears the alert and enables Plan and Execute without remounting the editor. The client must not add required fields the server does not require (e.g. `workflowId` is optional). The TypeScript `WorkflowRequestPayload` in `types/workflow.ts` is maintained by hand against `WorkflowResource._schemaDocument()`; change both together.
- **Blank until the user loads a sample.** If the editor started pre-filled, the "load sample" action would be a no-op on first render and tests could not observe it. The selected sample is client-side metadata and is never sent.
- **Actions.** *Plan* (`/plan`) and *Execute* (`/execute`) go through the JSON transport (`postJsonResource`), not the form transport, and unit tests click each button so a missing handler import fails in Vitest rather than as a Playwright timeout. Both run Ajv first; there is no separate Validate button. Each needs a loaded schema and its resource URL. Only one action runs at a time: the editor takes a guard and clears the previous result before the Ajv validation starts. Plan, Execute and Load sample are disabled until the run ends.
- **One result pane.** Ajv errors and server responses share a live region. It stays mounted so screen readers can announce new results. Starting an action clears only its contents. The placeholder sits outside the region so it stays silent. Each result has a source badge (`Ajv` / `Plan` / `Execute` / `Load`). Details start collapsed. When the action, tone or body changes, the alert collapses details before paint so the reset cannot undo the first click.
- **Result tone.** The editor shows danger for any non-2xx response or transport failure. It also shows danger if `parseResponse` rejects a 2xx response, including when `success === false` or `error` is truthy. For accepted responses, `resultToneFor` returns danger when Execute reports `execution.status === 'FAILED'`. Execute also shows danger for `execution: null` with errors because nothing ran. Otherwise, it returns warning for a non-empty `errors` array and success in all other cases.
- **Live validity.** `liveValidity: 'empty' | 'invalid' | 'ok'` is recomputed 300 ms after typing stops. An invalid value adds the textarea's `is-invalid` class. The textarea sets `aria-invalid` when `liveValidity` is `invalid` or the result comes from Ajv. Typing clears the current result only when that result came from Ajv.

ARIA carriers (each attribute has one job):

| Element | Attributes |
|---|---|
| Root `div.workflow-json-workspace` | `aria-busy={isBusy}` — only here, never duplicated on inner sections |
| Toolbar | `role="toolbar"` + `aria-label` |
| Textarea | `aria-invalid` (live invalid or Ajv result), `aria-describedby="workflow-json-result-panel"` only while the result is Ajv-sourced, `readOnly` while busy |
| Progress bar | `aria-hidden="true"` (decorative, prevents double announcements) |
| Result pane | Persistent `role="status" aria-live="polite"` region. The placeholder is a sibling of the empty region. |
