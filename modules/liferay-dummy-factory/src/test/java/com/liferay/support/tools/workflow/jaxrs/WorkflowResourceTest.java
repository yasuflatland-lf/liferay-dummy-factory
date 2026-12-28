package com.liferay.support.tools.workflow.jaxrs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactory;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.support.tools.workflow.WorkflowErrorPolicy;
import com.liferay.support.tools.workflow.WorkflowExecutionStatus;
import com.liferay.support.tools.workflow.WorkflowLiteralValue;
import com.liferay.support.tools.workflow.WorkflowReferenceParser;
import com.liferay.support.tools.workflow.WorkflowStepDefinition;
import com.liferay.support.tools.workflow.WorkflowStepExecutionResult;
import com.liferay.support.tools.workflow.WorkflowStepStatus;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;
import com.liferay.support.tools.workflow.adapter.core.RoleCreateWorkflowOperationAdapter;
import com.liferay.support.tools.workflow.dto.WorkflowExecuteResponseDto;
import com.liferay.support.tools.workflow.dto.WorkflowParameterDto;
import com.liferay.support.tools.workflow.dto.WorkflowPlanResponseDto;
import com.liferay.support.tools.workflow.dto.WorkflowRequestDto;
import com.liferay.support.tools.workflow.dto.WorkflowStepDto;
import com.liferay.support.tools.workflow.dto.WorkflowValidationErrorDto;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;
import com.liferay.support.tools.workflow.spi.WorkflowOperationAdapter;
import com.liferay.support.tools.workflow.spi.WorkflowStepResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class WorkflowResourceTest {

	@Test
	void nonAdminIsForbidden() {
		assertEquals(
			"Executing a workflow requires a company administrator.",
			WorkflowResource.forbiddenReason(false, false, List.of("role.create")));
	}

	@Test
	void omniadminWithoutCompanyAdminIsForbidden() {
		assertEquals(
			"Executing a workflow requires a company administrator.",
			WorkflowResource.forbiddenReason(false, true, List.of("role.create")));
	}

	@Test
	void companyAdminCanCreateRoles() {
		assertNull(WorkflowResource.forbiddenReason(
			true, false, List.of("role.create")));
	}

	@Test
	void companyAdminCannotCreateCompanies() {
		assertEquals(
			"company.create requires an omniadmin.",
			WorkflowResource.forbiddenReason(true, false, List.of("company.create")));
	}

	@Test
	void companyAdminCannotCreateCompaniesInLaterSteps() {
		assertEquals(
			"company.create requires an omniadmin.",
			WorkflowResource.forbiddenReason(
				true, false, List.of("role.create", "company.create")));
	}

	@Test
	void omniadminCanCreateCompanies() {
		assertNull(WorkflowResource.forbiddenReason(
			true, true, List.of("role.create", "company.create")));
	}

	@Test
	void companyAdminAllowsMissingOperationsUntilValidation() {
		assertNull(WorkflowResource.forbiddenReason(
			true, false, Arrays.asList(null, "role.create")));
	}

	@Test
	void planRejectsUnsupportedSchemaVersion() {
		WorkflowResource workflowResource = new WorkflowResource();

		WorkflowRequestDto request = new WorkflowRequestDto(
			"2.0", "wf-1", Map.of(),
			List.of(
				new WorkflowStepDto(
					"step-1", "unknown.operation", "idem-1",
					List.of(
						new WorkflowParameterDto("count", 1, null),
						new WorkflowParameterDto("baseName", "Demo", null)),
					null)));

		List<String> errorCodes = workflowResource.plan(
			request
		).errors(
		).stream(
		).map(
			error -> error.code()
		).toList();

		assertTrue(errorCodes.contains("SCHEMA_VERSION_UNSUPPORTED"));
	}

	@Test
	void planReportsOnlyUnknownOperationForStepWithParameters() {
		WorkflowResource workflowResource = new WorkflowResource();

		WorkflowRequestDto request = new WorkflowRequestDto(
			"1.0", "wf-1", Map.of(),
			List.of(
				new WorkflowStepDto(
					"step-1", "unknown.operation", "idem-1",
					List.of(
						new WorkflowParameterDto("count", 1, null),
						new WorkflowParameterDto("baseName", "Demo", null)),
					null)));

		assertEquals(
			List.of(
				new WorkflowValidationErrorDto(
					"UNKNOWN_OPERATION", "/steps/0/operation",
					"Unknown workflow operation: unknown.operation")),
			workflowResource.plan(request).errors());
	}

	@ParameterizedTest
	@MethodSource("_workflowSamples")
	void planAcceptsBundledSample(Path sample) throws IOException {
		WorkflowRequestDto request = _readSample(sample);
		WorkflowResource resource = new WorkflowResource();

		List<String> operations = request.steps().stream(
		).map(
			WorkflowStepDto::operation
		).distinct().toList();

		for (String operation : operations) {
			if (WorkflowOpenAPIDocumentBuilder.operationIdOf(operation) != null) {
				resource.bindSpiWorkflowOperationAdapter(new StubAdapter(operation));
			}
		}

		assertEquals(List.of(), resource.plan(request).errors());
	}

	@Test
	void planAcceptsNullableInputValues() {
		WorkflowResource resource = _resource(_success(), null);
		Map<String, Object> input = new LinkedHashMap<>();

		input.put("groupId", null);

		WorkflowPlanResponseDto response = resource.plan(
			_roleRequest("step-1", input, 1));

		assertEquals(List.of(), response.errors());
		assertNotNull(response.plan());

		Map<String, Object> plannedInput = response.plan().definition().input();

		assertTrue(plannedInput.containsKey("groupId"));
		assertNull(plannedInput.get("groupId"));
	}

	@Test
	void planAcceptsStepWithoutParameters() {
		WorkflowResource resource = new WorkflowResource();

		resource.bindSpiWorkflowOperationAdapter(new RoleAdapter(resource) {

			@Override
			public String operationName() {
				return "custom.op";
			}

		});

		WorkflowPlanResponseDto response = resource.plan(
			new WorkflowRequestDto(
				"1.0", "wf-1", Map.of(),
				List.of(
					new WorkflowStepDto(
						"step-1", "custom.op", "idem-1", null, null))));

		assertEquals(List.of(), response.errors());
		assertNotNull(response.plan());
		assertEquals(List.of(), response.plan().orderedSteps().get(0).parameters());
	}

	@Test
	void planAcceptsExplicitNullParameterValues() {
		WorkflowResource resource = _resource(_success(), null);
		WorkflowPlanResponseDto response = resource.plan(
			_roleRequest("step-1", Map.of(), null));

		assertEquals(List.of(), response.errors());
		assertNotNull(response.plan());

		WorkflowStepDefinition step = response.plan().orderedSteps().get(0);

		assertEquals("count", step.parameters().get(0).name());

		WorkflowLiteralValue count = assertInstanceOf(
			WorkflowLiteralValue.class, step.parameters().get(0).source());

		assertNull(count.value());
	}

	@ParameterizedTest
	@MethodSource("_stepIds")
	void stepIdGrammarIsConsistent(String id, boolean accepted) {
		WorkflowResource resource = _resource(_success(), null);
		WorkflowPlanResponseDto response = resource.plan(
			_roleRequest(id, Map.of(), 1));

		assertEquals(
			accepted,
			response.errors().stream().noneMatch(
				error -> "/steps/0/id".equals(error.path())));

		if (accepted) {
			assertEquals(List.of(), response.errors());
			assertEquals(id, _stepDefinition(id).id());
		}
		else {
			assertThrows(IllegalArgumentException.class, () -> _stepDefinition(id));
		}

		assertEquals(accepted, _parsesAsStepId(id));

		String pattern = _pattern(_stepSchema(resource.schema()), "id");

		assertEquals(accepted, Pattern.compile(pattern).matcher(id).matches());
	}

	@Test
	void planRejectsUnsupportedStepIdCharacters() {
		WorkflowResource workflowResource = new WorkflowResource();

		WorkflowRequestDto request = new WorkflowRequestDto(
			"1.0", "wf-1", Map.of(),
			List.of(
				new WorkflowStepDto(
					"bad id", "unknown.operation", "idem-1",
					List.of(
						new WorkflowParameterDto("count", 1, null),
						new WorkflowParameterDto("baseName", "Demo", null)),
					null)));

		List<String> errorCodes = workflowResource.plan(
			request
		).errors(
		).stream(
		).map(
			error -> error.code()
		).toList();

		assertTrue(errorCodes.contains("STEP_ID_INVALID"));
	}

	@ParameterizedTest
	@MethodSource("_incompleteSteps")
	void planRejectsIncompleteSteps(
		WorkflowStepDto step, WorkflowValidationErrorDto expectedError) {

		WorkflowResource resource = _resource(_success(), null);
		WorkflowStepDto first = _roleRequest("step-1", Map.of(), 1).steps().get(0);
		WorkflowPlanResponseDto response = resource.plan(
			new WorkflowRequestDto(
				"1.0", "wf-1", Map.of(), Arrays.asList(first, step)));

		assertEquals(List.of(expectedError), response.errors());
		assertNull(response.plan());
	}

	@ParameterizedTest
	@MethodSource("_invalidParameters")
	void planRejectsInvalidParameters(
		WorkflowParameterDto parameter, List<WorkflowValidationErrorDto> expectedErrors) {

		List<Map<String, Object>> calls = new ArrayList<>();
		WorkflowResource resource = _resource(_success(), null, calls);
		WorkflowPlanResponseDto response = resource.plan(_request(parameter));

		assertEquals(expectedErrors, response.errors());
		assertNull(response.plan());
		assertEquals(List.of(), calls);
	}

	@Test
	void planReportsRequestShapeErrorsBeforeWorkflowErrors() {
		WorkflowResource resource = _resource(_success(), null);
		WorkflowStepDto first = new WorkflowStepDto(
			"step-1", "unknown.operation", "idem-1", List.of(), null);
		WorkflowStepDto second = _request(
			new WorkflowParameterDto("descripton", "Literal", null)
		).steps().get(1);

		WorkflowPlanResponseDto response = resource.plan(
			new WorkflowRequestDto("1.0", "wf-1", Map.of(), List.of(first, second)));

		assertEquals(
			List.of(
				new WorkflowValidationErrorDto(
					"UNKNOWN_PARAMETER", "/steps/1/params/2/name",
					"Unknown parameter: descripton")),
			response.errors());
		assertNull(response.plan());

		WorkflowStepDto corrected = new WorkflowStepDto(
			second.id(), second.operation(), second.idempotencyKey(),
			second.params().subList(0, 2), second.onError());

		response = resource.plan(
			new WorkflowRequestDto("1.0", "wf-1", Map.of(), List.of(first, corrected)));

		assertEquals(
			List.of(
				new WorkflowValidationErrorDto(
					"UNKNOWN_OPERATION", "/steps/0/operation",
					"Unknown workflow operation: unknown.operation")),
			response.errors());
		assertNotNull(response.plan());
	}

	@ParameterizedTest
	@MethodSource("_invalidParameters")
	void executeRejectsInvalidParametersBeforeRunningAnyStep(
			WorkflowParameterDto parameter, List<WorkflowValidationErrorDto> expectedErrors)
		throws ReflectiveOperationException {

		List<Map<String, Object>> calls = new ArrayList<>();
		WorkflowResource resource = _resource(_success(), null, calls);

		_signInCompanyAdmin(resource);

		WorkflowExecuteResponseDto response = resource.execute(
			TestModelProxyUtil.proxy(HttpServletRequest.class, Map.of()),
			_request(parameter));

		assertEquals(expectedErrors, response.errors());
		assertNull(response.execution());
		assertEquals(List.of(), calls);
	}

	@ParameterizedTest
	@MethodSource("_validReferences")
	void planAndExecuteAcceptValidReferences(String from, Object expectedDescription)
		throws ReflectiveOperationException {

		List<Map<String, Object>> calls = new ArrayList<>();
		WorkflowResource resource = _resource(_success(), null, calls);
		WorkflowRequestDto request = _request(
			new WorkflowParameterDto("description", null, from));

		WorkflowPlanResponseDto plan = resource.plan(request);

		assertEquals(List.of(), plan.errors());
		assertNotNull(plan.plan());

		_signInCompanyAdmin(resource);

		WorkflowExecuteResponseDto response = resource.execute(
			TestModelProxyUtil.proxy(HttpServletRequest.class, Map.of()), request);

		assertEquals(List.of(), response.errors());
		assertEquals(WorkflowExecutionStatus.SUCCEEDED, response.execution().status());
		assertEquals(2, calls.size());
		assertEquals(expectedDescription, calls.get(1).get("description"));
	}

	@Test
	void schemaUsesParserReferencePattern() {
		WorkflowResource resource = new WorkflowResource();
		Map<?, ?> step = _stepSchema(resource.schema());

		assertEquals(
			WorkflowReferenceParser.REFERENCE_PATTERN.pattern(),
			_pattern(_parameterSchemas(step).get(1), "from"));
	}

	@Test
	void schemaPublishesStepAndParameterPatterns() {
		WorkflowResource resource = new WorkflowResource();
		Map<?, ?> step = _stepSchema(resource.schema());

		assertEquals("^[A-Za-z0-9_-]+$", _pattern(step, "id"));
		assertEquals("\\S", _pattern(step, "idempotencyKey"));

		List<Map<?, ?>> branches = _parameterSchemas(step);

		assertEquals(2, branches.size());

		for (Map<?, ?> branch : branches) {
			assertEquals("\\S", _pattern(branch, "name"));
		}

		assertEquals(
			"^(input(\\.[A-Za-z_][A-Za-z0-9_-]*(\\.[A-Za-z_][A-Za-z0-9_-]*|\\[[0-9]+\\])*)?" +
				"|steps\\.[A-Za-z0-9_-]+(\\.[A-Za-z_][A-Za-z0-9_-]*(\\.[A-Za-z_][A-Za-z0-9_-]*|\\[[0-9]+\\])*)?)$",
			_pattern(branches.get(1), "from"));
	}

	@Test
	void functionsAndSchemaPublishReferenceSyntax() {
		WorkflowResource resource = _resource(_success(), null);
		String suffix =
			" Append any number of .<property> and [<index>] segments; " +
				"an index can only follow a property or another index.";
		List<Map<String, String>> expected = List.of(
			Map.of(
				"pattern", "input", "example", "input",
				"description", "Read the whole workflow input."),
			Map.of(
				"pattern", "steps.<stepId>", "example", "steps.createSite",
				"description", "Read the whole result of an earlier step."),
			Map.of(
				"pattern", "input.<property>", "example", "input.groupId",
				"description", "Read a value from workflow input." + suffix),
			Map.of(
				"pattern", "steps.<stepId>.<property>",
				"example", "steps.createSite.items[0].groupId",
				"description", "Read a value from an earlier step result." + suffix));

		WorkflowReferenceParser parser = new WorkflowReferenceParser();

		for (Map<String, Object> document :
				List.of(resource.functions(), resource.schema())) {

			List<?> syntax = assertInstanceOf(
				List.class, document.get("referenceSyntax"));

			assertEquals(expected, syntax);

			for (Object entry : syntax) {
				String example = (String)((Map<?, ?>)entry).get("example");

				assertEquals(example, parser.parse(example).expression());
			}
		}
	}

	@Test
	void executeUsesOneAdapterSnapshotPerRequest()
		throws ReflectiveOperationException {

		WorkflowResource resource = new WorkflowResource();
		WorkflowRequestDto request = _roleRequest("step-1", Map.of(), 1);

		_signInCompanyAdmin(resource);

		RoleAdapter adapter = _bindRoleAdapter(resource);

		adapter.arm();

		WorkflowExecuteResponseDto response = resource.execute(
			TestModelProxyUtil.proxy(HttpServletRequest.class, Map.of()), request);

		assertEquals(List.of(), response.errors());
		assertEquals(WorkflowExecutionStatus.SUCCEEDED, response.execution().status());
		assertEquals(1, adapter._calls);
		assertEquals(
			List.of(
				new WorkflowValidationErrorDto(
					"UNKNOWN_OPERATION", "/steps/0/operation",
					"Unknown workflow operation: role.create")),
			resource.plan(request).errors());
	}

	@Test
	void executeOperationUsesOneAdapterSnapshotPerRequest() {
		WorkflowResource resource = new WorkflowResource();
		RoleAdapter adapter = _bindRoleAdapter(resource);

		adapter.arm();

		assertEquals(200, _executeRole(resource).status());
		assertEquals(1, adapter._calls);
		_assertUnknownRole(resource);
		assertEquals(1, adapter._calls);
	}

	@Test
	void unbindingOlderAdapterKeepsReplacement() {
		WorkflowResource resource = new WorkflowResource();
		RoleAdapter first = _bindRoleAdapter(resource);
		RoleAdapter second = _bindRoleAdapter(resource);

		assertEquals(200, _executeRole(resource).status());
		assertEquals(0, first._calls);
		assertEquals(1, second._calls);

		resource.unbindSpiWorkflowOperationAdapter(first);

		assertEquals(200, _executeRole(resource).status());
		assertEquals(0, first._calls);
		assertEquals(2, second._calls);

		resource.unbindSpiWorkflowOperationAdapter(second);

		_assertUnknownRole(resource);
		assertEquals(0, first._calls);
	}

	@Test
	void unbindingReplacementRestoresOlderAdapter() {
		WorkflowResource resource = new WorkflowResource();
		RoleAdapter first = _bindRoleAdapter(resource);
		RoleAdapter second = _bindRoleAdapter(resource);

		resource.unbindSpiWorkflowOperationAdapter(second);

		assertEquals(200, _executeRole(resource).status());
		assertEquals(1, first._calls);
		assertEquals(0, second._calls);

		resource.unbindSpiWorkflowOperationAdapter(first);

		_assertUnknownRole(resource);
	}

	@Test
	void unknownOperationReturns404() {
		WorkflowResource resource = _resource(_success(), null);
		WorkflowResource.OperationOutcome outcome = resource.executeOperation(
			1L, 1L, "nope.create", Map.of());

		assertEquals(404, outcome.status());
		assertEquals("OPERATION_UNKNOWN", _errors(outcome).get(0).code());
	}

	@Test
	void unmappedRegisteredOperationReturns404WithoutExecuting() {
		AtomicBoolean executed = new AtomicBoolean();
		WorkflowResource resource = new WorkflowResource();

		resource.bindSpiWorkflowOperationAdapter(new WorkflowOperationAdapter() {

			@Override
			public WorkflowStepResult execute(
				WorkflowExecutionContext context, Map<String, Object> parameters) {

				executed.set(true);

				return _success();
			}

			@Override
			public String operationName() {
				return "custom.op";
			}
		});

		WorkflowResource.OperationOutcome outcome = resource.executeOperation(
			1L, 1L, "custom.op", Map.of());

		assertEquals(404, outcome.status(), "Unexpected outcome: " + outcome);
		assertEquals("OPERATION_UNKNOWN", _errors(outcome).get(0).code());
		assertEquals(false, executed.get(), "Unmapped adapter must not execute");
	}

	@Test
	void mbReplyAcceptsFakerEnableAndLocale() {
		AtomicBoolean executed = new AtomicBoolean();
		WorkflowResource resource = new WorkflowResource();

		resource.bindSpiWorkflowOperationAdapter(new WorkflowOperationAdapter() {

			@Override
			public WorkflowStepResult execute(
				WorkflowExecutionContext context, Map<String, Object> parameters) {

				assertEquals(true, parameters.get("fakerEnable"));
				assertEquals("en_US", parameters.get("locale"));
				executed.set(true);

				return _success();
			}

			@Override
			public String operationName() {
				return "mbReply.create";
			}
		});

		WorkflowResource.OperationOutcome outcome = resource.executeOperation(
			1L, 1L, "mbReply.create",
			Map.of(
				"count", 1, "threadId", 101L, "body", "Reply",
				"fakerEnable", true, "locale", "en_US"));

		assertEquals(200, outcome.status(), "Unexpected outcome: " + outcome);
		assertTrue(executed.get(), "Reply adapter was not executed");
	}

	@Test
	void unknownParametersReturn400WithoutExecuting() {
		AtomicBoolean executed = new AtomicBoolean();
		WorkflowResource resource = new WorkflowResource();

		resource.bindSpiWorkflowOperationAdapter(new WorkflowOperationAdapter() {

			@Override
			public WorkflowStepResult execute(
				WorkflowExecutionContext context, Map<String, Object> parameters) {

				executed.set(true);

				return _success();
			}

			@Override
			public String operationName() {
				return "user.create";
			}
		});

		WorkflowResource.OperationOutcome typoOutcome = resource.executeOperation(
			1L, 1L, "user.create",
			Map.of("count", 1, "baseName", "user", "fakerenable", true));

		assertEquals(400, typoOutcome.status());
		assertEquals(
			List.of(new WorkflowValidationErrorDto(
				"UNKNOWN_PARAMETER", "/fakerenable",
				"Unknown parameter: fakerenable")),
			_errors(typoOutcome));
		assertEquals(false, executed.get());

		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("count", 1);
		parameters.put("baseName", "user");
		parameters.put("userId", 999L);
		parameters.put("companyId", 888L);

		WorkflowResource.OperationOutcome identityOutcome = resource.executeOperation(
			1L, 1L, "user.create", parameters);

		assertEquals(400, identityOutcome.status());
		assertEquals(
			List.of(
				new WorkflowValidationErrorDto(
					"UNKNOWN_PARAMETER", "/companyId", "Unknown parameter: companyId"),
				new WorkflowValidationErrorDto(
					"UNKNOWN_PARAMETER", "/userId", "Unknown parameter: userId")),
			_errors(identityOutcome));
		assertEquals(false, executed.get());
	}

	@Test
	void missingRequiredParameterReturns400() {
		WorkflowResource resource = _resource(_success(), null);
		WorkflowResource.OperationOutcome outcome = resource.executeOperation(
			1L, 1L, "role.create", Map.of("baseName", "role"));

		assertEquals(400, outcome.status());
		assertTrue(!_errors(outcome).isEmpty());
		assertEquals(400, resource.executeOperation(1L, 1L, "role.create", null).status());
	}

	@Test
	void succeededStepReturns200() {
		WorkflowResource.OperationOutcome outcome = _resource(_success(), null).executeOperation(
			1L, 1L, "role.create", Map.of("count", 1, "baseName", "role"));

		assertEquals(200, outcome.status());
		WorkflowStepExecutionResult step = assertInstanceOf(
			WorkflowStepExecutionResult.class, outcome.body());
		assertEquals(WorkflowStepStatus.SUCCEEDED, step.status());
		assertEquals("step", step.stepId());
		assertEquals("role.create", step.operation());
	}

	@Test
	void failedStepReturns422() {
		WorkflowResource.OperationOutcome outcome = _resource(
			new WorkflowStepResult(false, 1, 0, 1, List.of(), "boom"), null
		).executeOperation(
			1L, 1L, "role.create", Map.of("count", 1, "baseName", "role"));

		assertEquals(422, outcome.status());
		WorkflowStepExecutionResult step = assertInstanceOf(
			WorkflowStepExecutionResult.class, outcome.body());
		assertEquals(WorkflowStepStatus.FAILED, step.status());
		assertEquals("boom", step.error().message());
	}

	@Test
	void adapterExceptionReturns422() {
		WorkflowResource.OperationOutcome outcome = _resource(
			null, new IllegalArgumentException("count must be less than or equal to 1000")
		).executeOperation(
			1L, 1L, "role.create", Map.of("count", 1001, "baseName", "role"));

		assertEquals(422, outcome.status());
		WorkflowStepExecutionResult step = assertInstanceOf(
			WorkflowStepExecutionResult.class, outcome.body());
		assertEquals(WorkflowStepStatus.FAILED, step.status());
		assertTrue(step.error().message().contains("1000"));
	}

	@Test
	void zeroCountReturns422() {
		WorkflowResource resource = new WorkflowResource();

		resource.bindSpiWorkflowOperationAdapter(
			new RoleCreateWorkflowOperationAdapter());

		WorkflowResource.OperationOutcome outcome = resource.executeOperation(
			1L, 1L, "role.create", Map.of("count", 0, "baseName", "zero-role"));

		assertEquals(422, outcome.status());
		WorkflowStepExecutionResult step = assertInstanceOf(
			WorkflowStepExecutionResult.class, outcome.body());
		assertEquals(WorkflowStepStatus.FAILED, step.status());
		assertEquals("count must be greater than 0", step.error().message());
	}

	@SuppressWarnings("unchecked")
	private static List<WorkflowValidationErrorDto> _errors(
		WorkflowResource.OperationOutcome outcome) {

		return (List<WorkflowValidationErrorDto>)((Map<?, ?>)outcome.body()).get(
			"errors");
	}

	private static Stream<Arguments> _incompleteSteps() {
		WorkflowValidationErrorDto missingId = new WorkflowValidationErrorDto(
			"STEP_ID_REQUIRED", "/steps/1/id", "Step id is required.");
		WorkflowValidationErrorDto missingOperation = new WorkflowValidationErrorDto(
			"STEP_OPERATION_REQUIRED", "/steps/1/operation",
			"Step operation is required.");
		WorkflowValidationErrorDto missingKey = new WorkflowValidationErrorDto(
			"STEP_IDEMPOTENCY_KEY_REQUIRED", "/steps/1/idempotencyKey",
			"Step idempotencyKey is required.");

		return Stream.of(
			Arguments.of(
				null,
				new WorkflowValidationErrorDto(
					"STEP_REQUIRED", "/steps/1", "A workflow step is required.")),
			Arguments.of(
				new WorkflowStepDto(null, "role.create", "idem-2", List.of(), null),
				missingId),
			Arguments.of(
				new WorkflowStepDto("  ", "role.create", "idem-2", List.of(), null),
				missingId),
			Arguments.of(
				new WorkflowStepDto("step-2", null, "idem-2", List.of(), null),
				missingOperation),
			Arguments.of(
				new WorkflowStepDto("step-2", "  ", "idem-2", List.of(), null),
				missingOperation),
			Arguments.of(
				new WorkflowStepDto("step-2", "role.create", null, List.of(), null),
				missingKey),
			Arguments.of(
				new WorkflowStepDto("step-2", "role.create", "  ", List.of(), null),
				missingKey));
	}

	private static Stream<Arguments> _invalidParameters() {
		WorkflowValidationErrorDto both = new WorkflowValidationErrorDto(
			"STEP_PARAMETER_VALUE_AND_FROM", "/steps/1/params/2",
			"A parameter must have either value or from, not both.");
		WorkflowValidationErrorDto blank = new WorkflowValidationErrorDto(
			"STEP_PARAMETER_FROM_INVALID", "/steps/1/params/2/from",
			"from must not be blank.");

		WorkflowValidationErrorDto missingName = new WorkflowValidationErrorDto(
			"STEP_PARAMETER_NAME_REQUIRED", "/steps/1/params/2/name",
			"Parameter name is required.");

		return Stream.of(
			Arguments.of(
				null,
				List.of(
					new WorkflowValidationErrorDto(
						"STEP_PARAMETER_REQUIRED", "/steps/1/params/2",
						"A workflow parameter is required."))),
			Arguments.of(
				new WorkflowParameterDto(null, 1, null), List.of(missingName)),
			Arguments.of(
				new WorkflowParameterDto("  ", 1, null), List.of(missingName)),
			Arguments.of(
				new WorkflowParameterDto("descripton", "Literal", null),
				List.of(
					new WorkflowValidationErrorDto(
						"UNKNOWN_PARAMETER", "/steps/1/params/2/name",
						"Unknown parameter: descripton"))),
			Arguments.of(
				new WorkflowParameterDto("description", "Literal", "input.description"),
				List.of(both)),
			Arguments.of(
				new WorkflowParameterDto("description", null, "   "), List.of(blank)),
			Arguments.of(
				new WorkflowParameterDto("description", false, "   "),
				List.of(both, blank)),
			Arguments.of(
				new WorkflowParameterDto("description", null, "input[0]"),
				List.of(
					new WorkflowValidationErrorDto(
						"STEP_PARAMETER_FROM_INVALID", "/steps/1/params/2/from",
						"invalid reference segment: [0]"))),
			Arguments.of(
				new WorkflowParameterDto("description", null, "input.items[2147483648]"),
				List.of(
					new WorkflowValidationErrorDto(
						"STEP_PARAMETER_FROM_INVALID", "/steps/1/params/2/from",
						"reference index is too large"))));
	}

	private static Stream<Arguments> _validReferences() {
		return Stream.of(
			Arguments.of("input.description", "From input"),
			Arguments.of("steps.step-1.items[0].roleId", 1L));
	}

	private static List<Path> _workflowSamples() throws IOException {
		Path directory = Path.of(
			"../..", "integration-test/src/test/resources/workflow-samples");

		try (Stream<Path> files = Files.list(directory)) {
			List<Path> samples = files.filter(
				path -> Files.isRegularFile(path) && path.toString().endsWith(".json")
			).sorted().toList();

			assertTrue(!samples.isEmpty(), "No workflow samples in " + directory);

			return samples;
		}
	}

	private static WorkflowRequestDto _readSample(Path sample) throws IOException {
		return new ObjectMapper().readValue(sample.toFile(), WorkflowRequestDto.class);
	}

	private static boolean _parsesAsStepId(String id) {
		WorkflowReferenceParser parser = new WorkflowReferenceParser();

		try {
			return id.equals(parser.parse("steps." + id).stepId());
		}
		catch (IllegalArgumentException illegalArgumentException) {
			return false;
		}
	}

	private static WorkflowStepDefinition _stepDefinition(String id) {
		return new WorkflowStepDefinition(
			id, "role.create", "idem-1", List.of(), WorkflowErrorPolicy.FAIL_FAST);
	}

	private static Stream<Arguments> _stepIds() {
		return Stream.of(
			Arguments.of("a", true), Arguments.of("step-1", true),
			Arguments.of("1-a_b", true), Arguments.of("_", true),
			Arguments.of("-", true), Arguments.of("", false),
			Arguments.of("  ", false), Arguments.of("bad id", false),
			Arguments.of("a.b", false), Arguments.of("a[0]", false),
			Arguments.of("a\n", false), Arguments.of("\u00e9", false),
			Arguments.of("\u0661", false));
	}

	private static WorkflowRequestDto _roleRequest(
		String id, Map<String, Object> input, Integer count) {

		return new WorkflowRequestDto(
			"1.0", "wf-1", input,
			List.of(
				new WorkflowStepDto(
					id, "role.create", "idem-1",
					List.of(
						new WorkflowParameterDto("count", count, null),
						new WorkflowParameterDto("baseName", "role", null)),
					null)));
	}

	private static WorkflowRequestDto _request(WorkflowParameterDto parameter) {
		return new WorkflowRequestDto(
			"1.0", "wf-1", Map.of("description", "From input"),
			List.of(
				new WorkflowStepDto(
					"step-1", "role.create", "idem-1",
					List.of(
						new WorkflowParameterDto("count", 1, null),
						new WorkflowParameterDto("baseName", "First", null)),
					null),
				new WorkflowStepDto(
					"step-2", "role.create", "idem-2",
					Arrays.asList(
						new WorkflowParameterDto("count", 1, null),
						new WorkflowParameterDto("baseName", "Second", null),
						parameter),
					null)));
	}

	private static WorkflowResource _resource(
		WorkflowStepResult result, RuntimeException exception) {

		return _resource(result, exception, new ArrayList<>());
	}

	private static WorkflowResource _resource(
		WorkflowStepResult result, RuntimeException exception,
		List<Map<String, Object>> calls) {

		WorkflowResource resource = new WorkflowResource();

		resource.bindSpiWorkflowOperationAdapter(new WorkflowOperationAdapter() {

			@Override
			public WorkflowStepResult execute(
				WorkflowExecutionContext context, Map<String, Object> parameters) {

				calls.add(parameters);

				assertEquals(1L, context.userId());
				assertEquals(1L, context.companyId());

				if (exception != null) {
					throw exception;
				}

				return result;
			}

			@Override
			public String operationName() {
				return "role.create";
			}

		});

		return resource;
	}

	private static void _signInCompanyAdmin(WorkflowResource resource)
		throws ReflectiveOperationException {

		User user = TestModelProxyUtil.proxy(
			User.class, Map.of("getUserId", 1L, "getCompanyId", 1L, "isGuestUser", false));
		PermissionChecker checker = TestModelProxyUtil.proxy(
			PermissionChecker.class, Map.of("isCompanyAdmin", true));

		_setField(
			resource, "_portal",
			TestModelProxyUtil.proxy(Portal.class, Map.of("getUser", user)));
		_setField(
			resource, "_permissionCheckerFactory",
			TestModelProxyUtil.proxy(
				PermissionCheckerFactory.class, Map.of("create", checker)));
	}

	private static void _setField(
			WorkflowResource resource, String name, Object value)
		throws ReflectiveOperationException {

		Field field = WorkflowResource.class.getDeclaredField(name);

		field.setAccessible(true);
		field.set(resource, value);
	}

	private static WorkflowStepResult _success() {
		return new WorkflowStepResult(
			true, 1, 1, 0, List.of(Map.of("roleId", 1L)), null);
	}

	private static void _assertUnknownRole(WorkflowResource resource) {
		WorkflowResource.OperationOutcome outcome = _executeRole(resource);

		assertEquals(404, outcome.status());
		assertEquals("OPERATION_UNKNOWN", _errors(outcome).get(0).code());
	}

	private static RoleAdapter _bindRoleAdapter(WorkflowResource resource) {
		RoleAdapter adapter = new RoleAdapter(resource);

		resource.bindSpiWorkflowOperationAdapter(adapter);

		return adapter;
	}

	private static WorkflowResource.OperationOutcome _executeRole(
		WorkflowResource resource) {

		return resource.executeOperation(
			1L, 1L, "role.create", Map.of("count", 1, "baseName", "role"));
	}

	@SuppressWarnings("unchecked")
	private static List<Map<?, ?>> _parameterSchemas(Map<?, ?> step) {
		Map<?, ?> items = (Map<?, ?>)_property(step, "params").get("items");

		return (List<Map<?, ?>>)items.get("oneOf");
	}

	private static String _pattern(Map<?, ?> schema, String name) {
		return assertInstanceOf(
			String.class, _property(schema, name).get("pattern"),
			"Missing schema pattern for " + name);
	}

	private static Map<?, ?> _property(Map<?, ?> schema, String name) {
		Map<?, ?> properties = (Map<?, ?>)schema.get("properties");

		return assertInstanceOf(
			Map.class, properties.get(name), "Missing schema property " + name);
	}

	private static Map<?, ?> _stepSchema(Map<String, Object> document) {
		Map<?, ?> schema = (Map<?, ?>)document.get("schema");

		return (Map<?, ?>)_property(schema, "steps").get("items");
	}

	private record StubAdapter(String operationName) implements WorkflowOperationAdapter {

		@Override
		public WorkflowStepResult execute(
			WorkflowExecutionContext context, Map<String, Object> parameters) {

			throw new AssertionError("Planning must not execute " + operationName);
		}

	}

	private static class RoleAdapter implements WorkflowOperationAdapter {

		public RoleAdapter(WorkflowResource resource) {
			_resource = resource;
		}

		public void arm() {
			_armed = true;
		}

		@Override
		public WorkflowStepResult execute(
			WorkflowExecutionContext context, Map<String, Object> parameters) {

			_calls++;

			return _success();
		}

		@Override
		public String operationName() {
			if (_armed) {
				_armed = false;

				_resource.unbindSpiWorkflowOperationAdapter(this);
			}

			return "role.create";
		}

		private boolean _armed;
		private int _calls;
		private final WorkflowResource _resource;

	}

}
