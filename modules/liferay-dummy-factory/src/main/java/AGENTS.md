# Backend Java

Scope: `modules/liferay-dummy-factory/src/main/java/`. Also obey [`../../../AGENTS.md`](../../../AGENTS.md) (module) and the root [`AGENTS.md`](../../../../../AGENTS.md).

Explanations live in [`docs/architecture/backend.md`](../../../../../docs/architecture/backend.md); Liferay API facts in [`docs/reference/liferay-dxp-api.md`](../../../../../docs/reference/liferay-dxp-api.md). Read the relevant section before changing a Creator, resource command or workflow adapter.

## Contracts (do not break)

- **Creators** return `BatchResult<T>` via `BatchResult.success(...)` / `failure(...)`, declare `throws Throwable`, and wrap each entity in `BatchTransaction.run(...)`. No local `TransactionConfig`, no direct `TransactionInvokerUtil`. New Creators get all of this from [`BatchRunner.run`](../../../../../docs/architecture/backend.md#creators); do not write another loop.
- **`success` is strict** (`count == requested`); `error` is set iff `success == false`; `requested`/`skipped` always present; the items key is `items`. A catch-and-continue loop must count `skipped`.
- **Input boundary:** reject user input (never rewrite it), sanitize generated data (`ScreenNameSanitizer`), and throw validation errors before the first transaction.
- **Resource commands** delegate to `PortletJsonCommandTemplate.serveJsonWithProgress` (see [Resource commands](../../../../../docs/architecture/backend.md#resource-commands) for exceptions), serialize with `ResourceCommandUtil.toJson`, read optional ids with `parseOptionalId`, validate ids with `validatePositiveId` (plain `< 0` only where `0` is a sentinel). The failure field name is `error` — nothing else.
- **New `/ldf/*` command** ⇒ register it in `view.jsp` (resource URL + `actionResourceURLs` entry) in the same change.
- **Workflow adapters** return `WorkflowResultNormalizer.normalize(...)`, read optional parameters with `WorkflowParameterValues.optional*`, and expose exactly the same item fields, in the same order, as the resource command ([parity table](../../../../../docs/reference/workflow-api.md#rc--workflow-adapter-field-parity)). When a `*BatchSpec` changes, update both the adapter and any `*Request` helper.
- **`parseBatchSpec`** requires a `baseName` field in the matching frontend form.
- **Constants** shared between layers live in `constants/LDFPortletKeys`; the service layer never references a resource command class (e.g. use `LDFPortletKeys.DOCUMENT_TEMP_FOLDER_NAME`).
- **UseCase** only for read-only, non-fatal enrichment after the Creator (catch `Exception`, ERROR with the exception, sentinel values). Never inside a Creator loop; not for mere field projection.
- **`DataListProvider`** needing request parameters overrides the 3-argument `getOptions`. Validate every entity ID with `CompanyScopedIds` before querying. See [Data list providers](../../../../../docs/architecture/backend.md#data-list-providers).

## Liferay APIs

- `jakarta.portlet.*` imports only, and the portlet component declares `jakarta.portlet.version=4.0` (DXP 2026; packaging rules are in the module `AGENTS.md`).
- Changed Liferay service signatures (`addGroup`, `addUserWithWorkflow`, `addCategory`, …) are catalogued in [`liferay-dxp-api.md`](../../../../../docs/reference/liferay-dxp-api.md#service-api-signatures). Check it before calling one; add to it when you find a new one.

## Java conventions

- Tabs. Private members `_prefixed`. Liferay continuation indent (wrapped parameters +2 tabs, `throws` +1 tab).
- Imports: `com.liferay.*`, then third-party, then `java.*`/`javax.*`, then `org.*`, blank line between groups. No unused imports.
- `@Component(property = {...}, service = X.class)` with one quoted property per line and `service` after the property array.
- Prefer `@Reference` services over `*Util` statics (exception: `BatchTransaction` encapsulates `TransactionInvokerUtil`).
- A `@Component` with a test constructor also declares an explicit public no-arg constructor — OSGi DS needs it (`CompanyCreateWorkflowOperationAdapter`).
- No speculative abstractions, no defensive try/catch around internal code, comments only for non-obvious *why*.
- A new class under `utils/` gets a matching JUnit test in `src/test/java` ([unit-test rules](../../test/AGENTS.md)).
