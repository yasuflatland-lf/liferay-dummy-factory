# Workflow API reference

The JAX-RS application at `/o/ldf-workflow` that runs multi-step workflows. This file is the source of truth for the request/response contract and per-operation behaviour. A gentler introduction for users is [`guides/workflows.md`](../guides/workflows.md); the editor UI is described in [`architecture/frontend.md`](../architecture/frontend.md#workflow-json-tab).

## Endpoints

| Method and path | Purpose |
|---|---|
| `GET /o/ldf-workflow/functions` | Registered operations with parameter metadata (type, required, description, default) |
| `GET /o/ldf-workflow/schema` | JSON Schema of the request; includes the current `operation` enum and the `from` syntax |
| `POST /o/ldf-workflow/plan` | Validate a workflow without running it |
| `POST /o/ldf-workflow/execute` | Validate, then run the steps |
| `POST /o/ldf-workflow/operations/{operation}` | Run one operation with literal parameters — see [per-operation tools](#per-operation-tools) |
| `GET /o/ldf-workflow/openapi.json` | OpenAPI 3.1.0 document, JSON only — see [MCP tool set](#mcp-tool-set) |

Registration uses the OSGi JAX-RS whiteboard: `osgi.jaxrs.application.base=/ldf-workflow` (Liferay serves it under `/o`), `osgi.jaxrs.name=ldf-workflow`, and `osgi.jaxrs.application.select=(osgi.jaxrs.name=ldf-workflow)` on the resource.

### Authentication

Browser callers must send the session cookie **and** a CSRF token ([why](../architecture/frontend.md#server-communication)). Scripts authenticate with Basic Auth.

`execute` and `operations/{operation}` reject a Guest (or unresolvable) user with HTTP 401 and a `Basic realm="PortalRealm"` challenge. That includes a user whose account is not usable yet, such as one with a pending password reset ([why](dxp-runtime-config.md#when-basic-auth-falls-through-to-guest)). A signed-in user must be a company administrator; otherwise the response is HTTP 403 with a `FORBIDDEN` error. `company.create` additionally requires an omniadmin, including when it appears in a later workflow step. These checks run before validation or execution. Steps always run as the signed-in user and that user's company. No operation declares `userId` or `companyId` as parameters. `/plan`, `/execute` and `operations/{operation}` reject both names with `UNKNOWN_PARAMETER`. The guard lives in `WorkflowResource`, so `functions`, `schema`, `plan` and `openapi.json` stay anonymous. Liferay MCP fetches `openapi.json` without credentials ([Liferay MCP Server](dxp-runtime-config.md#liferay-mcp-server)), and `plan` only validates. MCP invocations are checked as the MCP user because the internal forward carries that user as the `USER_ID` request attribute and `WorkflowResource` builds its own `PermissionChecker` for that user, rather than using MCP's permission checker. The authorization features in `McpToolSetSpec` call `/o/ldf-workflow` directly with Basic Auth (or no credentials for Guest), asserting 401 and non-admin 403 responses and verifying through JSONWS that rejected requests create no roles; they do not test authorization through MCP.

Portlet authorization is described under [Resource commands](../architecture/backend.md#resource-commands).

## Request

```json
{
  "schemaVersion": "1.0",
  "workflowId": "sample-site-pipeline",
  "input": {"pageTitle": "Welcome"},
  "steps": [
    {
      "id": "createSite",
      "operation": "site.create",
      "idempotencyKey": "site-1",
      "params": [
        {"name": "count", "value": 1},
        {"name": "baseName", "value": "demo-site"}
      ]
    },
    {
      "id": "createLayout",
      "operation": "layout.create",
      "idempotencyKey": "layout-1",
      "params": [
        {"name": "count", "value": 1},
        {"name": "baseName", "value": "home"},
        {"name": "groupId", "from": "steps.createSite.items[0].groupId"},
        {"name": "type", "value": "portlet"}
      ]
    }
  ]
}
```

- `schemaVersion` and `steps` are required; `workflowId` and `input` are optional.
- Each step requires `id`, `operation` and `idempotencyKey`; `onError` is optional.
- Give each parameter exactly one of `value` (a literal JSON value) or `from` (a reference). The published schema rejects a parameter with neither, but the server accepts it as a literal `null`, because it cannot tell it from an explicit `"value": null`, which is supported. A non-null `value` together with `from` triggers `STEP_PARAMETER_VALUE_AND_FROM`. The server treats `"value": null` alongside `from` as absent, although the published schema rejects that combination. A blank or malformed `from` triggers `STEP_PARAMETER_FROM_INVALID`.

### Reference syntax

```
input
steps.<stepId>
input.<property>
steps.<stepId>.<property>
```

On its own, `input` resolves to the whole input object and `steps.<stepId>` resolves to the whole step result. You can append any number of `.<property>` and `[<index>]` segments. An index can only follow a property or another index.

- `<property>` starts with an ASCII letter or `_`. The remaining characters can be ASCII letters, digits, `_` or `-`. You cannot reference input properties such as `page title` or `1st`. Using them in `from` returns `STEP_PARAMETER_FROM_INVALID`.
- `<stepId>` contains one or more ASCII letters, digits, `_` or `-`.
- `<index>` is a zero-based decimal number up to `2147483647`.

Examples: `input.pageTitle`, `steps.createSite.items[0].groupId`. A reference may only point to an earlier step.

## Execution model

- `plan` validates the workflow without running any steps. See [Validation errors](#validation-errors).
- `execute` runs the same validation first. If it fails, the response carries `errors` and `execution` is `null`.
- Otherwise steps run sequentially; each successful step's result is available to later `from` references.
- `onError.policy` supports only `FAIL_FAST`: execution stops at the first failing step.
- `execute` answers HTTP 200 even when a step fails; the failure is in the body.

### Validation errors

Both `/plan` and `/execute` answer HTTP 200 with validation errors in `errors`. Validation runs in two stages.

1. `WorkflowResource._validateRequest` checks the request shape. If it finds any errors, including `UNKNOWN_PARAMETER`, both endpoints return those errors immediately. The `/plan` response has `plan: null`.
2. Only requests that pass the first stage reach `WorkflowEngine.validate`, which checks workflow semantics. `/plan` returns any errors alongside the plan.

The table lists request-shape errors through `STEP_PARAMETER_FROM_INVALID`, followed by workflow semantics errors. In the paths, `i` and `j` are zero-based step and parameter indices.

| Code | Path | Cause |
|---|---|---|
| `REQUEST_REQUIRED` | `/` | The request is null. |
| `SCHEMA_VERSION_REQUIRED` | `/schemaVersion` | The schema version is missing or blank. |
| `SCHEMA_VERSION_UNSUPPORTED` | `/schemaVersion` | The schema version is unsupported. |
| `STEPS_REQUIRED` | `/steps` | The step list is missing or empty. |
| `STEP_REQUIRED` | `/steps/<i>` | The step is null. |
| `STEP_ID_REQUIRED` | `/steps/<i>/id` | The step id is missing or blank. |
| `STEP_ID_INVALID` | `/steps/<i>/id` | The id contains characters other than ASCII letters, digits, hyphens or underscores. |
| `STEP_OPERATION_REQUIRED` | `/steps/<i>/operation` | The operation is missing or blank. |
| `STEP_IDEMPOTENCY_KEY_REQUIRED` | `/steps/<i>/idempotencyKey` | The idempotency key is missing or blank. |
| `STEP_PARAMETER_REQUIRED` | `/steps/<i>/params/<j>` | The parameter is null. |
| `STEP_PARAMETER_NAME_REQUIRED` | `/steps/<i>/params/<j>/name` | The name is missing or blank. |
| `UNKNOWN_PARAMETER` | `/steps/<i>/params/<j>/name` | The operation does not declare this name. The message is `Unknown parameter: <name>`. This error is not reported for a step whose operation is unknown. |
| `STEP_PARAMETER_VALUE_AND_FROM` | `/steps/<i>/params/<j>` | Both `value` and `from` are non-null. |
| `STEP_PARAMETER_FROM_INVALID` | `/steps/<i>/params/<j>/from` | `from` is blank or malformed. |
| `DUPLICATE_STEP_ID` | `/steps/<i>/id` | An earlier step has the same id. |
| `UNKNOWN_OPERATION` | `/steps/<i>/operation` | The operation is unknown. |
| `DUPLICATE_PARAMETER_NAME` | `/steps/<i>/params/<j>/name` | The name already appears in this step. |
| `UNKNOWN_STEP_REFERENCE` | `/steps/<i>/params/<j>/from` | The referenced step does not exist. |
| `STEP_REFERENCE_ORDER` | `/steps/<i>/params/<j>/from` | The reference targets the current step or a later step. |
| `INVALID_STEP` | `/steps/<i>` | The step omits a required parameter. |

### Execute response

| Field | Content |
|---|---|
| `execution` | `null` when validation failed, otherwise a `WorkflowExecutionResult` with one result per step |
| `errors` | empty when validation passed, otherwise structured validation errors |

A step's `result` follows the [batch response contract](../architecture/backend.md#batch-response-contract) only when the adapter returns a result, including a reported failure. If parameter resolution or the adapter throws, the step has `error.code` set to `STEP_EXECUTION_FAILED` and `result` is `null`. A Java `Error` escapes the engine instead, so the request returns no execution response. Steps with status `NOT_EXECUTED` have both `result` and `error` set to `null`.

The engine's `WorkflowStepResult` enforces the three rules of that contract, but accepts `requested == 0`. `count` need not equal the number of `items` because `webContent.create` returns one item per site (see the `WebContentCreator` exception in the [batch response contract](../architecture/backend.md#batch-response-contract)).

## Operations

`GET /functions` is authoritative for parameters. The table lists what each operation creates and the behaviour that is not visible from parameter metadata.

| Operation | Creates | Notes |
|---|---|---|
| `company.create` | virtual instances | Rejects surrounding whitespace in `webId`, `virtualHostname` and `mx`. See [generated names](../architecture/backend.md#generated-names). |
| `organization.create` | organizations | Creates an organization site only when `site` is `true` |
| `role.create` | roles | |
| `site.create` | sites | A normal top-level site unless a parent or other site options are passed |
| `user.create` | users | When Faker is off, the lowercased `baseName` must match `^[a-z0-9._-]+$`. It cannot start with a dot or contain consecutive dots. See [generated names](../architecture/backend.md#generated-names) for screen names and email addresses. See [role requirements](../architecture/backend.md#input-boundary-policy). |
| `blogs.create` | blog entries | Requires `groupId > 0` and non-blank `content`. Trackback URLs are stored on the entry only when `allowTrackbacks` is `true`. No requests are sent to those URLs. |
| `document.create` | documents | Requires `groupId > 0`. A non-zero `folderId` must belong to `groupId` (see [input boundary policy](../architecture/backend.md#input-boundary-policy)). `uploadedFiles` names files the calling user uploaded to the portlet's temporary folder for the same `groupId`. If any file cannot be loaded, the request fails without creating documents or deleting files. Loaded files are deleted after the batch succeeds or fails, so upload them again before reuse in another step or run. Blank entries are ignored. An empty list generates placeholder text files (`"Test document: <title>"`). |
| `layout.create` | pages | needs `groupId > 0` |
| `webContent.create` | web content articles | See [web content modes](#web-content-modes). `groupIds` accepts a scalar `from` reference as a one-element list. The optional [`locales`](../architecture/backend.md#web-content-locales) parameter selects article languages. Input `count` is per site. Each site returns one item (`{groupId, siteName, created, failed, error?}`), so `steps.<id>.items[0].groupId` indexes sites. The result reports `requested = count × groupIds.length` and the total articles created as `count`. |
| `vocabulary.create` | vocabularies | needs `groupId > 0` |
| `category.create` | categories | needs `groupId > 0` and a vocabulary |
| `mbCategory.create` | message-board categories | needs `groupId > 0` |
| `mbThread.create` | message-board threads | Requires `groupId > 0`. A non-zero `categoryId` must belong to `groupId` (see [input boundary policy](../architecture/backend.md#input-boundary-policy)). |
| `mbReply.create` | replies | requires `count`, `threadId`, `body`; has **no** `baseName`. Subjects are `RE: reply <n>`. |

- **`count` is capped per step** and larger values are rejected, never truncated; for `webContent.create` the cap applies to `count × groupIds.length` — see the [count cap](../architecture/backend.md#parameters-batchspec-and-batchspec).
- For `webContent.create`, see [how the article factories use `locales`](../architecture/backend.md#web-content-locales).
- Referenced entity IDs follow the shared [input boundary policy](../architecture/backend.md#input-boundary-policy).
- **`groupId: 0` is not "the default site".** Site-scoped operations reject it. Chain a `site.create` step and reference `steps.<id>.items[0].groupId`.
- **Optional parameters** use `WorkflowParameterValues.optional*` helpers, which return the default for missing or null values. Optional numeric, boolean, and enum readers also use the default for blank strings. `optionalString` returns blank strings as given. Boolean readers accept `true` and `false` in any letter case but reject surrounding whitespace. Numeric readers trim strings before parsing. Required parameters use `require*` helpers that reject missing values. Adapters read parameters through these `optional*` and `require*` helpers and do not re-implement their rules. For integer parameters, readers reject fractional or out-of-range JSON numbers and never truncate them.
- **Array parameters.** A scalar string is split on commas. Blank tokens are skipped. A scalar string with only blank tokens, such as `","`, counts as no value. Each element of a JSON array is one value, commas included. String arrays skip null and blank elements. ID arrays reject null, blank and non-positive elements. Optional ID arrays can be empty. Required ID arrays must have at least one ID.
- **Taxonomy startup fallback.** If the OSGi registration of the `vocabulary.create` / `category.create` adapters is momentarily missing, `WorkflowResource` registers those two operations directly from the Creator services so `/functions` and `/plan` keep working. The fallback is limited to these two operations.

### Web content modes

For `webContent.create`, `createContentsType` selects the mode. The API rejects malformed integers in any mode. It checks only the selected mode's requirements.

| `createContentsType` | Requirements |
|---|---|
| `0` (simple, default) | `baseArticle` must contain non-whitespace text. |
| `1` (dummy) | `titleWords` and `totalParagraphs` must each be at least 1. `randomAmount` must be at least 0. |
| `2` (structure/template) | `ddmStructureId` and `ddmTemplateId` must both be positive. |

## RC ↔ workflow adapter field parity

A resource command's `toJson` lambda and the matching adapter's item mapper expose **the same fields in the same order**, so a `from` reference resolves identically whichever path created the entity. Add a field to both in the same change. A `?` marks a field present only when set.

| Entity | Item fields |
|---|---|
| Category | `categoryId`, `groupId`, `vocabularyId`, `name` |
| Vocabulary | `vocabularyId`, `groupId`, `name` |
| MBCategory | `categoryId`, `groupId`, `name` |
| MBThread | `categoryId`, `groupId`, `messageId`, `subject`, `threadId` |
| MBReply | `body`, `messageId`, `subject` |
| Company | `companyId`, `webId` |
| Organization | `name`, `organizationId` |
| Role | `name`, `roleId`, `type` |
| Site | `groupId`, `name`, `inheritContent`, `parentGroupId`, `publicLayoutSetPrototypeUuid?`, `privateLayoutSetPrototypeUuid?` |
| User | `emailAddress`, `screenName`, `userId`, `groupId?`, `publicLayoutSetPrototypeUuid?`, `privateLayoutSetPrototypeUuid?` |
| Blogs | `entryId`, `title` |
| Document | `fileEntryId`, `title` |
| Layout | `friendlyURL`, `layoutId`, `name`, `plid` |

## Bundled samples

Each sample is one JSON file under `integration-test/src/test/resources/workflow-samples/`. That file is the single source: `WorkflowSampleTemplateSpec` loads it from the classpath, the UI ships a copy in `workflowJsonWorkspace.ts`, and `workflowJsonWorkspace.parity.test.ts` deep-equals the two.

| Sample | Operations | What it demonstrates |
|---|---|---|
| `site-and-page` | `site.create`, `layout.create` | Minimal dependency chain |
| `company-user-organization` | `company.create`, `user.create`, `organization.create` | Independent top-level entities |
| `vocabulary-and-category` | `site.create`, `vocabulary.create`, `category.create` | A step referencing two earlier steps |
| `role` | `role.create` | Single site-independent step |
| `documents` | `site.create`, `document.create` | Placeholder documents and `count: 2` |
| `blogs-and-web-content` | `site.create`, `blogs.create`, `webContent.create` | Two steps consuming one parent; scalar `groupIds` |
| `message-boards` | `site.create`, `mbCategory.create`, `mbThread.create`, `mbReply.create` | Longest chain: category → thread → reply |

Adding a sample: create the fixture first, then the TS copy, then extend the parity test.

## MCP tool set

`GET /openapi.json` turns this application into a Liferay MCP Server tool set (design: [ADR-0010](../adr/0010-mcp-via-liferay-mcp-server.md); container setup: [Liferay MCP Server](dxp-runtime-config.md#liferay-mcp-server)).

- **Publication**: `WorkflowResource` carries `openapi.resource=true` and `openapi.resource.path=/ldf-workflow` and exposes `getOpenAPI(HttpServletRequest, String, UriInfo)`, which Liferay looks up by reflection. Keep that exact signature. The document is built by `WorkflowOpenAPIDocumentBuilder` from the same request schema `/schema` returns, with `$schema` and `$id` removed, plus the registered function descriptors for the typed per-operation request schemas. There is no `api.version` property and no version path segment.
- **Tool set name**: `ldf-workflow`.
- **Tools** (`operationId`s): `getWorkflowFunctions` (`GET /functions`), `getWorkflowSchema` (`GET /schema`), `planWorkflow` (`POST /plan`), `executeWorkflow` (`POST /execute`), plus one tool per operation ([per-operation tools](#per-operation-tools)). **The operationIds are public API: do not rename them.** A rename breaks every MCP profile that pinned the tool. `WorkflowOpenAPIDocumentBuilderTest.operationIdsAreStable` locks the four coarse names; `McpToolSetSpec` locks all 18 names.
- **Invocation through the `default` profile** uses the meta tool `postToolSetToolSetNameToolInvoke`. A tool with a JSON request body takes the workflow request nested twice under `body`: `{"toolSetName": "ldf-workflow", "toolName": "planWorkflow", "body": {"body": <workflow request>}}`. The outer `body` is the meta tool's payload. The inner `body` is how Liferay maps an operation's request body into tool input. Tools without a request body take `"body": {}`.
- **Error mapping**: Liferay reports `isError=true` only for HTTP status >= 300. `/plan` and authorized `/execute` requests return 200 even on validation errors or a failed step, so an MCP caller must read `errors` and `execution.status` in the body. Per-operation tools do surface failures as `isError=true` because they return HTTP 400, 404 or 422. Authentication and authorization failures also surface as `isError=true` ([Authentication](#authentication)).
- **Stale definitions after a redeploy (measured on the pinned DXP image)**: after changing a `summary` in the builder and redeploying the JAR into a running container, `/o/ldf-workflow/openapi.json` served the new text right away, but `getToolSetToolSetNameToolSummariesPage` and `getToolSetToolSetNameTool` kept the old text until the container was restarted. Liferay caches each tool set's OpenAPI document per company in memory. **Workaround: restart the container** (`docker restart <container>`; verified) after a redeploy that changes the OpenAPI document.
- **Regression guard**: `McpToolSetSpec`.

### Per-operation tools

Each per-operation tool calls `POST /operations/<operation>` with a plain parameter object (for example `{"count": 3, "baseName": "mcpuser"}`). It accepts **literal values only, no `from`**. It runs one step through the workflow engine and returns the step result directly: `{stepId, operation, status, result: {success, requested, count, skipped, items, error}, error}`. Through the MCP meta tool, nest the parameter object under `body.body` as for the coarse POST tools.

This table is the single source of truth for per-operation tool names. `WorkflowOpenAPIDocumentBuilder`'s fixed operationId table must match it, and `WorkflowOperationIdCoverageTest` checks coverage and uniqueness.

| Workflow operation | operationId |
|---|---|
| `blogs.create` | `createBlogsEntries` |
| `category.create` | `createCategories` |
| `company.create` | `createCompanies` |
| `document.create` | `createDocuments` |
| `layout.create` | `createLayouts` |
| `mbCategory.create` | `createMBCategories` |
| `mbReply.create` | `createMBReplies` |
| `mbThread.create` | `createMBThreads` |
| `organization.create` | `createOrganizations` |
| `role.create` | `createRoles` |
| `site.create` | `createSites` |
| `user.create` | `createUsers` |
| `vocabulary.create` | `createVocabularies` |
| `webContent.create` | `createWebContents` |

HTTP status contract:

| Status | Meaning | Body |
|---|---|---|
| 200 | Step succeeded | Step result with `status: SUCCEEDED` |
| 400 | Request or plan validation failed (for example a missing required parameter) | `errors` list |
| 400 | Body contains keys absent from the operation descriptor, including `userId` and `companyId` | `errors` list with `UNKNOWN_PARAMETER`, one per unknown key in sorted order |
| 401 | Guest or unresolvable user; rejected before validation or execution | Authentication challenge |
| 403 | User fails the [authorization rule](#authentication); rejected before validation or execution | `errors` list with `FORBIDDEN` |
| 404 | Operation is unknown or has no mapped tool | `errors` list with `OPERATION_UNKNOWN` |
| 422 | Step failed or adapter threw an exception, including invalid values such as a count out of range | Step result with `status: FAILED` |

The [count cap](../architecture/backend.md#parameters-batchspec-and-batchspec) is checked during adapter execution, so `count: 0` and a count above the cap return 422, while an omitted required `count` returns 400.

### `ldf` profile

The dedicated profile `ldf` at `/o/mcp/ldf` is provisioned by `McpProfileProvisioner`, never by the bundle ([ADR-0010](../adr/0010-mcp-via-liferay-mcp-server.md)); run it with the [`setupMcpProfile` task](test-harness.md#mcp-profile-task-setupmcpprofile). It pins every `ldf-workflow` tool, so a tool with a request body takes it nested once under `body` (`{"body": {"count": 1, "baseName": "x"}}`), not twice as with the `default`-profile meta tool.

- **Profile storage (2026.Q4+)**: `/o/mcp/server-profiles` holds `name`, `description`, `instructions` and a `profileStatus` picklist (`active` / `inactive`). Each pinned tool is its own `/o/mcp/server-profile-tools` entry with `toolSetName`, `toolName` and the profile's external reference code in `r_mcpServerProfileToTools_l_mcpServerProfileERC`. An active profile must have at least one tool, and an inactive one answers HTTP 404 on `/o/mcp/<name>`. So the provisioner upserts the profile `LDF_MCP_PROFILE` as inactive, adds the missing tools and deletes the stale ones, then activates it. The `tools` text field of 2026.Q3 is gone, and unknown fields in a request body are silently ignored: the Q3 request still succeeds but leaves an inactive profile without tools.
- **Verification**: the provisioner checks `tools/list` on `/o/mcp/ldf` against the discovered tool set.
- **No restart needed for a profile update**: it is visible on the next `tools/list`. After a redeploy that adds or renames tools, restart the container before re-running `setupMcpProfile`, because the provisioner discovers tools through the cached tool set ([Stale definitions after a redeploy](#mcp-tool-set)).
- **Regression guard**: `McpProfileSpec`.

## Limitations

- Sequential execution only; `FAIL_FAST` only.
- The JSON Schema describes the generic step shape. Per-operation required parameters are exposed through `/functions` and enforced at validation time, not encoded as schema branches. Typed per-operation request schemas exist only in `openapi.json`, for the [per-operation tools](#per-operation-tools).
