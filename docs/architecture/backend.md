# Backend architecture

The Java side of the bundle: how a request becomes entities, and the contracts every Creator, resource command and workflow adapter must keep. Start with [`overview.md`](overview.md) for the big picture. Coding rules for this area are in [`src/main/java/AGENTS.md`](../../modules/liferay-dummy-factory/src/main/java/AGENTS.md); Liferay API facts are in [`reference/liferay-dxp-api.md`](../reference/liferay-dxp-api.md).

## Layers

| Layer | Package | Responsibility |
|---|---|---|
| Resource command | `portlet.actions` | Parse the request, validate user input, build value objects, call the Creator (or UseCase), serialize the result |
| UseCase (optional) | `service.usecase` | Call a Creator, then do read-only enrichment that must not fail the batch |
| Creator | `service` | Create N entities, one transaction each, and return `BatchResult<T>` |
| Value objects | `service` | `BatchSpec`, `*BatchSpec`, `EmailDomain`, `AssetTagNames`, `RoleType`, `SiteMembershipType` |
| Workflow adapter | `workflow.adapter.*` | Expose a Creator as a workflow operation |
| Data list provider | `service.datalist` | Serve dropdown options through `/ldf/data` |

## Input boundary policy

Every input falls into exactly one category, and each category has exactly one strategy. Mixing them causes either silent UX bugs or flaky tests.

| Input | Example | Strategy |
|---|---|---|
| User-supplied free text | `baseName` typed in a form | **Reject** at the resource command or Creator boundary with a clear error. Never rewrite it — a user who types `山田` must not silently get users named `-1, -2, -3`. |
| Externally generated data | Datafaker names, RNG output | **Sanitize** (e.g. `ScreenNameSanitizer`), because nobody can fix the input. |
| A choice from a closed set handed to an external generator | `locale` dropdown passed to Datafaker | A deterministic **fallback** to the generator's default is acceptable; the user's intent is preserved at the category level. Not a licence to rewrite free text. |

Notes:

- **Workflow JSON is user input.** A sample template reaches `UserCreator` through the same path as a form submission, so template values must pass the same validation (for example, for [`user.create` without Faker](../reference/workflow-api.md#operations), use `sample-workflow-user`, not `Sample Workflow User`).
- **`AssetTagNames` is the one normalizing parser for tags.** `AssetTagNames.of(String)` lowercases, trims, splits on commas, drops empty tokens and de-duplicates in first-seen order; blank input is `AssetTagNames.EMPTY`. Creators that attach tags call `ServiceContext.setAssetTagNames(tags.toArray())` only when `!tags.isEmpty()`. Liferay-side behaviour: [liferay-dxp-api](../reference/liferay-dxp-api.md#servicecontextsetassettagnames--auto-create-and-group-scope).
- **Entity IDs stay within the caller's virtual instance.** Every Creator validates incoming IDs through the shared `CompanyScopedIds` service before creating anything: sites/groups; parent groups and organizations; organization, role, user group and site memberships; site templates/layout set prototypes; vocabularies; message board categories and threads; document library and journal folders; and DDM structures and templates. New Creator ID parameters must follow this rule. The Blogs resource command also validates the author `userId` against the caller's company before calling the Creator. The portlet temp-file upload command checks its `groupId` before adding or deleting a temp file. [Data list providers](#data-list-providers) must follow this rule too. The caller's company comes from the entry point's companyId or the creator user. Creators throw `IllegalArgumentException` for missing entities or company mismatches. Resource commands and workflow adapters handle these exceptions like other input errors. A multi-site batch validates every ID before its first transaction; it cannot create in earlier sites before rejecting a later site. Zero is skipped only for optional IDs whose contract defines it as the root or no-selection sentinel. Omniadmin permission does not bypass this rule.
- When creating users, use regular role IDs in `roleIds`, site role IDs in `siteRoleIds`, and organization role IDs in `orgRoleIds`. `siteRoleIds` requires a site in `groupIds` or an organization with a site in `organizationIds`. If at least one target is a site, the Creator skips other valid targets without a site when assigning site roles. `orgRoleIds` requires `organizationIds`.
- **Site-scoped IDs** must also belong to the specified `groupId`. This check applies to the message board `categoryId` in `MBThreadCreator` and the document `folderId` in `DocumentCreator`. For both IDs, `0` means the root.
- **Validation runs outside the transaction.** Throw validation exceptions before the first `BatchTransaction.run(...)`; no transaction has started, so nothing needs rolling back, and the resource command's `catch (Throwable)` turns the exception into `{success: false, error}`.

## Batch response contract

Every batch Creator returns `BatchResult<T>` (record in `service`). [`WcmResourceCommand` (`/ldf/wcm`)](#resource-commands) uses its own per-site format. Other resource commands and workflow adapters use this shape for batch results.

```
{success, count, requested, skipped, items, error?}
```

| Field | Meaning |
|---|---|
| `success` | **Strict**: `count == requested`. Requesting 10 and creating 3 is a failure, not a partial success. |
| `count` | Entities actually created. |
| `requested` | Entities asked for. Always present. |
| `skipped` | Entities deliberately skipped by a catch-and-continue loop. Always present. |
| `items` | The created entities. The key is always `items` — never `users`, `roles`, … |
| `error` | Resource commands include `error` only on failure. Workflow JSON always includes it, with `null` on success. |

`BatchResult` and the engine's `workflow/WorkflowStepResult` enforce the same three rules:

1. `count >= 0`, `skipped >= 0`, and `count + skipped <= requested` (entities neither created nor skipped, such as the one that stopped a batch and those after it, are not counted).
2. `success == (count == requested)`.
3. `error` is non-blank if and only if `success == false`.

`BatchResult` also requires `requested > 0` and defensively copies `items`.

Construct results with the factories `BatchResult.success(requested, items, skipped)` and `BatchResult.failure(requested, items, skipped, error)`, which derive `count` from `items.size()`. The batch loop tracks `skipped` and passes it to the factory. Downstream code never reconstructs it.

The single exception is `WebContentCreator`: it batches across several sites and returns one item per site (`WebContentPerSiteResult {groupId, siteName, created, failed, error}`) so the UI can show "site A succeeded, site B failed". Its `count` is the total number of articles, not `items.size()`, so it uses the canonical constructor. Its `skipped` is the sum of the per-site `failed` counts, including articles never attempted because each site stops at its first failure. `WebContentPerSiteResult` mirrors the invariant per site: `failed > 0` ⇔ `error` is set.

The form sends `createContentsType` as a string. The workflow API accepts an integer. For the mode code and integer generation parameters, `WcmResourceCommand` uses `ResourceCommandUtil.parseOptionalInt`. The workflow adapter uses `WorkflowParameterValues.optionalInt`. `WebContentMode.fromCode` rejects unknown codes. `WebContentBatchSpec` requires a mode and enforces the [web content mode rules](../reference/workflow-api.md#web-content-modes).

`WebContentCreator` selects one `ArticleDraftFactory` per site. Inside each article transaction, the factory builds the localized title and description, content XML and DDM identifiers. The shared loop resolves the display name, saves the article, updates its lifecycle and reports progress and failures.

In structure/template mode, `StructureFieldValues` fills only required fields, including those nested in fieldsets. Optional fields stay empty.

| Field type | Generated value |
|---|---|
| `text` | Article title |
| `rich_text` | Escaped article title wrapped in `<p>` and `</p>` |
| `numeric` | `1` |
| `date` | `1970-01-01` |
| `checkbox` | `false` |
| `select`, `checkbox_multiple` | First option value in a JSON array, e.g. `["blue"]` |
| `radio` | First option value as plain text |
| `color` | `#000000` |

Fieldsets hold no value. If a required value has no rule or a required choice field has no options, `WebContentCreator` rejects the request before the first transaction with `IllegalArgumentException` and the message `ddmStructureId <id> has a required field '<name>' of type '<type>' that cannot be generated`.

In dummy mode (`createContentsType: 1`) article titles are generated by Datafaker; `baseName` is not used as the title. Tests that need to find the created articles cannot filter on `baseName` — order by `modifiedDate` descending and take the newest N, or use another deterministic field.

Apart from [`/ldf/wcm`](#resource-commands), each entry point has exactly one serializer:

- Resource command: `ResourceCommandUtil.toJson(result, item -> …)`.
- Workflow adapter: `WorkflowResultNormalizer.normalize(result, item -> …)` — public so adapters in sibling packages can use it.

Failure messages always go in the field `error` (`ResourceCommandUtil.setErrorResponse` writes it). The frontend reads no other name.

History: [ADR-0009](../adr/0009-unified-batch-result.md).

### Web content locales

Both `/ldf/wcm` and `webContent.create` pass `locales` to `WebContentBatchSpec` and call `WebContentCreator`. They report the same spec and Creator validation errors. Either error rejects the entire batch before the first transaction, so no site receives any articles.

- The workflow parser and scalar `/ldf/wcm` input omit blank tokens. For JSON arrays, `/ldf/wcm` rejects blank entries (see [resource commands](#resource-commands)). Each entry in the resulting array must be non-blank and unique. The constructor rejects null, blank or duplicate entries with `locales entries must be non-blank and unique`.
- Every language ID must be available in every target site. The Creator checks all sites and reports `locales entry '<id>' is not available in groupId <groupId>` on the first failure. The plugin converts the validated IDs without the company-level check of `LocaleUtil.fromLanguageId`, which substitutes the portal default. Liferay's Journal services still apply that check, so a site language that the company no longer offers is not guaranteed to be stored.

An empty array uses each target site's default locale without an availability check. Missing or blank input also produces an empty array. If the default locale lookup throws an exception, that site reports a failure and the other sites continue. For a missing group or an invalid configured language, Liferay returns the portal default.

The first resolved locale sets the article's default language. In all three modes, every requested locale gets the same title and description as the first. Dummy mode generates the title once, passing the first locale's language code to Datafaker. The factories reuse generated text without translating it.

## Creators

`BatchRunner` owns the entire batch loop for `VocabularyCreator`, `CategoryCreator`, `MBCategoryCreator`, `MBThreadCreator`, `MBReplyCreator`, `RoleCreator`, `OrganizationCreator`, `SiteCreator`, `LayoutCreator`, `BlogsCreator`, `CompanyCreator`, `UserCreator` and `DocumentCreator`. New Creators delegate to `BatchRunner.run`. Only `WebContentCreator` keeps its own loop because it [returns one result per site](#batch-response-contract).

The runner resolves each name with `NamingPolicy` and calls the Creator's factory in a separate `BatchTransaction.run` for each entity. It rethrows any `Error`. For other failures, it counts a skip and continues if the `SkipRule` matches. Otherwise it stops and returns a failed batch with the entities already created in `items`. Each skip logs a WARN with the stack trace. If the batch finishes with skips, `error` names the last skipped entity and gives the exception class and any non-blank message, for example `(last: 'Foo 3' DuplicateRoleException: {roleId=0})`. The runner reports progress after each creation or skip.

`RoleCreator` skips only `DuplicateRoleException`. `OrganizationCreator` skips only `DuplicateOrganizationException`. Invalid names (`RoleNameException`, `OrganizationNameException`) stop those two batches. `SiteCreator` skips `DuplicateGroupException` and `GroupKeyException`. `LayoutCreator` skips `LayoutFriendlyURLException` and `LayoutNameException`. `BlogsCreator` skips any `Exception`. `UserCreator` skips only `UserScreenNameException.MustNotBeDuplicate`. `DocumentCreator` skips any `PortalException`. All other Creators on `BatchRunner` use `SkipRule.NONE`.

If a site template disappears after the ID check, `LayoutSetPrototypeLinker` stops the `SiteCreator` batch. `UserCreator` links templates and stops on a missing template only when `generatePersonalSiteLayouts` is true. This prevents Liferay from silently creating an unlinked site. If the parent organization or thread disappears after the check, `OrganizationCreator` or `MBReplyCreator` stops the batch because Liferay would silently create a root organization or a new thread.

- `BatchTransaction` (in `utils`) owns the transaction configuration (`Propagation.REQUIRED`, rollback on `Exception`). If a transaction lifecycle listener throws an exception after commit, `BatchTransaction` logs it at ERROR and keeps the entity in the result. Creators never declare their own `TransactionConfig` or call `TransactionInvokerUtil` directly, so cross-cutting changes happen in one place.
- One transaction per entity means a failure in the middle of a batch does not roll back the entities already created.
- `create(...)` declares `throws Throwable` because `BatchTransaction.run` does; resource commands catch `Throwable`. Rationale and trade-offs: [ADR-0001 §7](../adr/0001-integration-test-architecture.md#7-creator-services-declare-throws-throwable).

### Generated names

`NamingPolicy.resolve(baseName, index)` uses a zero-based index. `n = index + 1`, so even a batch with `count = 1` gets a number. The separator keeps the first display names for `a` and `a1` distinct (`a 1` and `a1 1`).

Within a policy, different `(baseName, index)` pairs give different names. This holds for the exact strings passed to `resolve`. With Faker off, `UserCreator` lowercases the base first, so `Foo` and `foo` both give the screen name `foo-1`. Hostnames and [vocabulary names](../reference/liferay-dxp-api.md#known-endpoint-behaviour) that differ only in case can also collide.

Before the batch, Creators reject thread and reply subjects and company identifiers (`webId`, `virtualHostname`, `mx`) if the longest generated value exceeds the field limit from `ModelHintsUtil`. The check includes the highest number and the `RE: ` prefix for replies.

| Policy | Format | Values |
|---|---|---|
| `DISPLAY` | `<baseName> <n>` | Site, page, organization, role, vocabulary, category and message board category names. Blog, document and non-dummy web content titles. Thread and reply subjects (replies add `RE: ` in front). |
| `IDENTIFIER` | `<baseName>-<n>` | Non-Faker screen names use the lowercased base. The screen name also supplies the local part of the email address. |
| `HOST_PREFIX` | `<n>-<baseName>` | Company web ID, virtual hostname and mail domain (`mx`). |

### Parameters: `BatchSpec` and `*BatchSpec`

- `BatchSpec(count, baseName)` validates both in its compact constructor. `ResourceCommandUtil.parseBatchSpec(data)` reads `count` and `baseName` from the payload — so any form whose command uses it must include a `baseName` field.
- **Count cap.** `count` must be between 1 and `BatchSpec.MAX_COUNT` (1000) per request — per workflow step. Larger values are rejected with an error that states the limit, never truncated. `BatchSpec.validateCount` is the single check: the compact constructor, `ResourceCommandUtil.validateCount`, the workflow `WorkflowParameterValues` helpers and `WorkflowInputValidator.requireCount` all call it. Portlet forms mirror the cap with a `max` validator using `MAX_COUNT` from `js/config/constants.ts`. Web content `count` is per site, so `WebContentBatchSpec` also rejects `count × groupIds.length` above `BatchSpec.MAX_COUNT`. Decision: [ADR-0010](../adr/0010-mcp-via-liferay-mcp-server.md).
- When a Creator needs more than about five parameters, they move into a `*BatchSpec` record (`UserBatchSpec`, `WebContentBatchSpec`, `MBReplyBatchSpec`, …) that composes `BatchSpec batch`. Its compact constructor normalizes nullable inputs to their defaults (e.g. `null` tags → `AssetTagNames.EMPTY`), so callers need no null checks. Creators with few parameters (`OrganizationCreator`, `RoleCreator`) keep raw parameters plus `BatchSpec`.
- `EmailDomain.of(raw)` returns `liferay.com` for null or blank input. The constructor rejects domains that contain `@` or lack a period. `RoleType` and `SiteMembershipType` map UI strings to Liferay constants.
- `ResourceCommandUtil.parseCount` preserves the sign of integers outside the `int` range so positive overflow reports the count cap error.

## Resource commands

The portlet's Control Panel permission governs access to its resource commands. `/ldf/company` additionally requires the request's permission checker to be an omniadmin, matching DXP's Virtual Instances app: a company administrator of a secondary instance must not create virtual instances. `CompanyResourceCommandTest` covers the check. A denial returns the template's usual `{success:false, error}` JSON with HTTP 200, unlike the REST path's HTTP 403. REST and MCP authorization is defined in [Workflow API authentication](../reference/workflow-api.md#authentication).

Three commands bypass `PortletJsonCommandTemplate` and write their own responses. `DocumentUploadResourceCommand` handles multipart uploads, `DataListResourceCommand` returns an option array or `{error}`, and `ProgressResourceCommand` returns the completion percentage for progress polling.

The remaining commands delegate to the template.

```java
PortletJsonCommandTemplate.serveJsonWithProgress(
	resourceRequest, resourceResponse, _portal, _log,
	"Failed to create <entities>",
	(context, data, responseJson) -> {
		BatchSpec batchSpec = ResourceCommandUtil.parseBatchSpec(data);
		// parse and validate the rest of data, then call the Creator
		return ResourceCommandUtil.toJson(result, item -> item.toJSONObject());
	});
```

The template owns request parsing, the `ProgressManager` lifecycle, routing `IllegalArgumentException` and `Throwable` to `setErrorResponse`, and writing the JSON. `PortletJsonCommandContext` provides `getUserId()`, `getCompanyId()` and `getProgressCallback()`. Each command that uses the template keeps its own `_log` and `_portal` fields because it passes them to the template.

`JSONObject.getString` returns `""` for a missing key. The String and boolean overloads of `GetterUtil` ignore the supplied default for `""`. The numeric overloads, such as `getInteger` and `getLong`, return the default because `""` does not parse as a number. In a resource command, use `ResourceCommandUtil.optString` to read an optional string with a non-empty default. Use `ResourceCommandUtil.optBoolean` to read an optional boolean that defaults to `true`. Both helpers return the default for a missing or blank value. `UserResourceCommand` makes an exception for `male`. It reads `male` without the helper. A missing key gives `true`. A blank value gives `false`.

`ResourceCommandUtil.readStringList` reads `uploadedFiles` and `locales`. It trims each JSON array entry and preserves commas within names. It rejects nulls, non-strings and blank entries. For older callers, it splits a string on commas and skips blank entries. A missing or blank value gives an empty array.

Validation helpers in `ResourceCommandUtil`: `validateCount`, `validatePositiveId(id, field)`, `validateNotEmpty(value, field)`. Use `validatePositiveId` for every "must be > 0" id; write `if (id < 0)` only where `0` is a meaningful sentinel (e.g. `categoryId = 0` is the root message-board category). Read optional IDs with `parseOptionalId(data, field)`. It returns `0` for missing or blank values and rejects any other value that cannot be parsed as a `long`. `parseOptionalInt(data, key, defaultValue)` returns the supplied default for missing or blank values. It trims other values and rejects any that cannot be parsed as an `int`.

`WcmResourceCommand` returns its own JSON (`ok`, `totalRequested`, `totalCreated`, `perSite`) instead of `toJson`, and still writes `error` whenever `result.success()` is false. Like the workflow adapter, it rejects the whole request if any `groupIds` entry is not a positive ID.

A new command is only reachable from the UI and the test client after it is registered in `view.jsp` — see [adding an entity](../guides/adding-an-entity.md).

The UI sends `data` and `progressId` without a portlet namespace. Liferay filters these parameters out of the `ResourceRequest`, so `ParamUtil` cannot see them there. Resource commands read them from the original servlet request.

Both the batch command and the progress poll use `ProgressManager.resolveProgressId`. A missing or empty `progressId` defaults to `LDFPortletKeys.COMMON_PROGRESS_ID`. Any other value must match `[A-Za-z0-9_-]{1,64}` in full. The resolver rejects invalid IDs and returns valid IDs unchanged.

## UseCases: non-fatal enrichment

`UserCreateUseCase` and `SiteCreateUseCase` call their Creator and then look up extra data (layout-set prototype UUIDs) for a richer item DTO. Those lookups run after the entities are committed, so a failed lookup must not fail the batch. Both use cases catch `Exception`, log it at ERROR, and return `null`/`0L` for the optional fields.

This pattern is only for read-only enrichment after the Creator call. It never applies inside a Creator's per-entity loop. And a UseCase is only justified when such a secondary call exists — if the Creator returns a Liferay model whose getters already expose every needed field, map them in the command's `toJson` lambda.

## Data list providers

Dropdown options come from `DataListProvider` implementations under `service/datalist/`, collected by `DataListResourceCommand` (`/ldf/data`) through a `MULTIPLE`/`DYNAMIC` reference. Adding a source is one new `@Component(service = DataListProvider.class)`; the command does not change.

The `sites` provider loads all sites in the company in one query. It offers active sites at every level and excludes local staging copies (`Group.isStagingGroup()`). A site that stages to a remote live instance is still the local site and stays listed. A site appears only if the query returned all its ancestors. An inactive parent still counts and its name stays in the label. Each label joins the descriptive names from the top-level site down with ` / `, as in `Intranet / Sales`. The provider sorts options by label, ignoring case, and uses the group ID as the value.

The folder dropdown always lists the root first. The message board category dropdown lists the root first only when a site is selected.

The interface has two `getOptions` overloads. The default 3-argument one (`companyId, type, HttpServletRequest`) drops the request and calls the 2-argument one, so a provider that needs request parameters (such as `groupId`) must override the 3-argument overload. Examples: `VocabulariesDataListProvider`, `MBCategoriesDataListProvider`.

A provider that takes an entity ID such as `groupId` or `structureId` must validate each positive ID with `CompanyScopedIds` before querying. `CompanyScopedIds` throws `IllegalArgumentException` if the ID is unknown or belongs to another company. Providers must propagate both validation and query failures. They must never return an empty or partial list on failure. `DataListResourceCommand` logs the exception at ERROR and returns `{error: "Failed to load options for type: <type>"}` to the client. The response omits the `success` field and the exception message.

## Workflow adapters

Each operation (`site.create`, `user.create`, …) is a `WorkflowOperationAdapter` OSGi service under `workflow/adapter/{core,content,taxonomy,messageboards}`. An adapter reads its parameters with `WorkflowParameterValues` (`optional*` helpers for optional parameters), builds the same `*BatchSpec` the resource command builds, calls the Creator, and returns `WorkflowResultNormalizer.normalize(...)`.

An adapter's item mapper uses `LinkedHashMap` because `Map.of` does not guarantee [field order](../reference/workflow-api.md#rc--workflow-adapter-field-parity) and throws if a getter returns `null` after the entities have already been committed, leaving the step with `STEP_EXECUTION_FAILED` and no result.

Some adapters build their `*BatchSpec` in a `*Request` helper in the same package (e.g. `WebContentCreateRequest`). When a `*BatchSpec` gains a field, update both the adapter and the helper.

Operation-level behaviour and the field parity table: [`reference/workflow-api.md`](../reference/workflow-api.md).

## Test-only components

`BasicAuthTestSetup` and `SAPTestSetup` ship in the production JAR but stay inactive unless a matching `.config` is deployed (`ConfigurationPolicy.REQUIRE`); the test image deploys it from `configs/common/osgi/configs/`. The pattern and why each annotation is needed: [dxp-runtime-config](../reference/dxp-runtime-config.md#test-only-osgi-components).
