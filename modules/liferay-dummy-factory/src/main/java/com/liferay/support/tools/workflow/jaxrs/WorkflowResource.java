package com.liferay.support.tools.workflow.jaxrs;

import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactory;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.support.tools.service.CategoryCreator;
import com.liferay.support.tools.service.VocabularyCreator;
import com.liferay.support.tools.workflow.DefaultWorkflowFunction;
import com.liferay.support.tools.workflow.MapWorkflowFunctionRegistry;
import com.liferay.support.tools.workflow.WorkflowEngine;
import com.liferay.support.tools.workflow.WorkflowErrorPolicy;
import com.liferay.support.tools.workflow.WorkflowExecutionResult;
import com.liferay.support.tools.workflow.WorkflowExecutionStatus;
import com.liferay.support.tools.workflow.WorkflowFunction;
import com.liferay.support.tools.workflow.WorkflowFunctionDescriptor;
import com.liferay.support.tools.workflow.WorkflowFunctionFactory;
import com.liferay.support.tools.workflow.WorkflowFunctionParameter;
import com.liferay.support.tools.workflow.WorkflowLiteralValue;
import com.liferay.support.tools.workflow.WorkflowParameter;
import com.liferay.support.tools.workflow.WorkflowPlan;
import com.liferay.support.tools.workflow.WorkflowReferenceParser;
import com.liferay.support.tools.workflow.WorkflowReferenceValue;
import com.liferay.support.tools.workflow.WorkflowStepDefinition;
import com.liferay.support.tools.workflow.WorkflowValidationError;
import com.liferay.support.tools.workflow.adapter.taxonomy.CategoryCreateWorkflowOperationAdapter;
import com.liferay.support.tools.workflow.adapter.taxonomy.VocabularyCreateWorkflowOperationAdapter;
import com.liferay.support.tools.workflow.dto.WorkflowExecuteResponseDto;
import com.liferay.support.tools.workflow.dto.WorkflowOnErrorDto;
import com.liferay.support.tools.workflow.dto.WorkflowParameterDto;
import com.liferay.support.tools.workflow.dto.WorkflowPlanResponseDto;
import com.liferay.support.tools.workflow.dto.WorkflowRequestDto;
import com.liferay.support.tools.workflow.dto.WorkflowStepDto;
import com.liferay.support.tools.workflow.dto.WorkflowValidationErrorDto;
import com.liferay.support.tools.workflow.spi.WorkflowOperationAdapter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotAuthorizedException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;

@Component(
	property = {
		"openapi.resource=true",
		"openapi.resource.path=/ldf-workflow",
		"osgi.jaxrs.application.select=(osgi.jaxrs.name=ldf-workflow)",
		"osgi.jaxrs.resource=true"
	},
	service = Object.class
)
@Consumes(MediaType.APPLICATION_JSON)
@Path("/")
@Produces(MediaType.APPLICATION_JSON)
public class WorkflowResource {

	private static final String _BASIC_CHALLENGE =
		"Basic realm=\"PortalRealm\"";

	private static final String _COMPANY_CREATE = "company.create";

	private static final String _NON_BLANK_PATTERN = "\\S";

	@POST
	@Path("execute")
	public WorkflowExecuteResponseDto execute(
		@Context HttpServletRequest httpServletRequest,
		WorkflowRequestDto workflowRequestDto) {

		User user = _signedInUser(httpServletRequest);

		_requirePermission(user, _operations(workflowRequestDto));

		Map<String, WorkflowFunction> workflowFunctions = _workflowFunctions();
		WorkflowEngine workflowEngine = _workflowEngine(workflowFunctions);
		ValidationResult validationResult = _validatedPlan(
			workflowRequestDto, workflowEngine, workflowFunctions);

		if (!validationResult.errors().isEmpty()) {
			return new WorkflowExecuteResponseDto(null, validationResult.errors());
		}

		return new WorkflowExecuteResponseDto(
			workflowEngine.execute(
				validationResult.plan(), user.getUserId(), user.getCompanyId()),
			List.of());
	}

	@POST
	@Path("operations/{operation}")
	public Response executeOperation(
		@Context HttpServletRequest httpServletRequest,
		@PathParam("operation") String operation,
		Map<String, Object> parameters) {

		User user = _signedInUser(httpServletRequest);

		_requirePermission(user, Collections.singletonList(operation));

		OperationOutcome outcome = executeOperation(
			user.getUserId(), user.getCompanyId(), operation, parameters);

		return Response.status(
			outcome.status()
		).entity(
			outcome.body()
		).type(
			MediaType.APPLICATION_JSON
		).build();
	}

	static String forbiddenReason(
		boolean companyAdmin, boolean omniadmin, Collection<String> operations) {

		if (!companyAdmin) {
			return "Executing a workflow requires a company administrator.";
		}

		if (!omniadmin && operations.contains(_COMPANY_CREATE)) {
			return "company.create requires an omniadmin.";
		}

		return null;
	}

	OperationOutcome executeOperation(
		long userId, long companyId, String operation,
		Map<String, Object> parameters) {

		if (parameters == null) {
			parameters = Map.of();
		}

		Map<String, WorkflowFunction> workflowFunctions = _workflowFunctions();
		WorkflowFunction workflowFunction = workflowFunctions.get(operation);

		if (!(workflowFunction instanceof
				DefaultWorkflowFunction defaultWorkflowFunction) ||
			(WorkflowOpenAPIDocumentBuilder.operationIdOf(operation) == null)) {

			return new OperationOutcome(
				404,
				Map.of(
					"errors",
					List.of(
						new WorkflowValidationErrorDto(
							"OPERATION_UNKNOWN", "/operation",
							"Unknown operation: " + operation))));
		}

		List<WorkflowValidationErrorDto> errors = parameters.keySet().stream(
		).filter(
			key -> !_isDeclaredParameter(defaultWorkflowFunction.descriptor(), key)
		).sorted(
		).map(
			key -> new WorkflowValidationErrorDto(
				"UNKNOWN_PARAMETER",
				"/" + key.replace("~", "~0").replace("/", "~1"),
				"Unknown parameter: " + key)
		).toList();

		if (!errors.isEmpty()) {
			return new OperationOutcome(400, Map.of("errors", errors));
		}

		List<WorkflowParameterDto> params = new ArrayList<>();

		for (Map.Entry<String, Object> entry : parameters.entrySet()) {
			params.add(
				new WorkflowParameterDto(entry.getKey(), entry.getValue(), null));
		}

		WorkflowRequestDto request = new WorkflowRequestDto(
			"1.0", "operation-" + operation, Map.of(),
			List.of(
				new WorkflowStepDto(
					"step", operation, UUID.randomUUID().toString(), params, null)));
		WorkflowEngine workflowEngine = _workflowEngine(workflowFunctions);
		ValidationResult validationResult = _validatedPlan(
			request, workflowEngine, workflowFunctions);

		if (!validationResult.errors().isEmpty()) {
			return new OperationOutcome(
				400, Map.of("errors", validationResult.errors()));
		}

		WorkflowExecutionResult execution = workflowEngine.execute(
			validationResult.plan(), userId, companyId);

		return new OperationOutcome(
			(execution.status() == WorkflowExecutionStatus.SUCCEEDED) ? 200 : 422,
			execution.steps().get(0));
	}

	record OperationOutcome(int status, Object body) {
	}

	@GET
	@Path("functions")
	public Map<String, Object> functions() {
		Map<String, Object> document = new LinkedHashMap<>();
		List<Map<String, Object>> functions = new ArrayList<>();

		for (WorkflowFunction workflowFunction : _workflowFunctions().values()) {
			functions.add(_functionDocument(workflowFunction));
		}

		document.put("basePath", "/o/ldf-workflow");
		document.put("endpoint", "/functions");
		document.put("functions", List.copyOf(functions));
		document.put("referenceSyntax", _referenceSyntax());

		return Map.copyOf(document);
	}

	@GET
	@Path("openapi.json")
	public Response getOpenAPI(
		@Context HttpServletRequest httpServletRequest,
		@QueryParam("type") String type, @Context UriInfo uriInfo) {

		Map<String, WorkflowFunction> workflowFunctions = _workflowFunctions();

		return Response.ok(
			WorkflowOpenAPIDocumentBuilder.build(
				_schemaDocument(workflowFunctions),
				workflowFunctions.values().stream(
				).filter(
					DefaultWorkflowFunction.class::isInstance
				).map(
					DefaultWorkflowFunction.class::cast
				).map(
					DefaultWorkflowFunction::descriptor
				).toList())
		).build();
	}

	@POST
	@Path("plan")
	public WorkflowPlanResponseDto plan(WorkflowRequestDto workflowRequestDto) {
		Map<String, WorkflowFunction> workflowFunctions = _workflowFunctions();
		ValidationResult validationResult = _validatedPlan(
			workflowRequestDto, _workflowEngine(workflowFunctions), workflowFunctions);

		return new WorkflowPlanResponseDto(
			validationResult.plan(), validationResult.errors());
	}

	@GET
	@Path("schema")
	public Map<String, Object> schema() {
		Map<String, Object> document = new LinkedHashMap<>();

		document.put("basePath", "/o/ldf-workflow");
		document.put("endpoint", "/schema");
		document.put("schema", _schemaDocument(_workflowFunctions()));
		document.put("referenceSyntax", _referenceSyntax());
		document.put(
			"notes",
			List.of(
				"`from` supports `input.*` and `steps.<stepId>.*` references.",
				"Steps execute from top to bottom.",
				"`execute` stops at the first failing step because only FAIL_FAST is supported right now."));

		return Map.copyOf(document);
	}

	@Reference(
		cardinality = ReferenceCardinality.MULTIPLE,
		policy = ReferencePolicy.DYNAMIC
	)
	protected void bindSpiWorkflowOperationAdapter(
		WorkflowOperationAdapter workflowOperationAdapter) {

		_spiWorkflowOperationAdapters.add(workflowOperationAdapter);
	}

	protected void unbindSpiWorkflowOperationAdapter(
		WorkflowOperationAdapter workflowOperationAdapter) {

		_spiWorkflowOperationAdapters.remove(workflowOperationAdapter);
	}

	private Map<String, Object> _functionDocument(WorkflowFunction workflowFunction) {
		Map<String, Object> document = new LinkedHashMap<>();

		document.put("operation", workflowFunction.operation());

		if (workflowFunction instanceof DefaultWorkflowFunction defaultWorkflowFunction) {
			WorkflowFunctionDescriptor workflowFunctionDescriptor =
				defaultWorkflowFunction.descriptor();

			document.put("description", workflowFunctionDescriptor.description());
			document.put("parameters", _parameterDocuments(workflowFunctionDescriptor));
			document.put("resultShape", workflowFunctionDescriptor.resultShape());
		}
		else {
			document.put("description", workflowFunction.operation());
			document.put("parameters", List.of());
			document.put("resultShape", "WorkflowStepResult");
		}

		return Map.copyOf(document);
	}

	private boolean _isDeclaredParameter(
		WorkflowFunctionDescriptor descriptor, String name) {

		for (WorkflowFunctionParameter parameter : descriptor.parameters()) {
			if (parameter.name().equals(name)) {
				return true;
			}
		}

		return false;
	}

	private List<Map<String, Object>> _parameterDocuments(
		WorkflowFunctionDescriptor workflowFunctionDescriptor) {

		List<Map<String, Object>> parameters = new ArrayList<>();

		for (WorkflowFunctionParameter workflowFunctionParameter :
				workflowFunctionDescriptor.parameters()) {

			Map<String, Object> parameter = new LinkedHashMap<>();

			parameter.put("name", workflowFunctionParameter.name());
			parameter.put("type", workflowFunctionParameter.type());
			parameter.put("required", workflowFunctionParameter.required());
			parameter.put("description", workflowFunctionParameter.description());

			if (workflowFunctionParameter.defaultValue() != null) {
				parameter.put("default", workflowFunctionParameter.defaultValue());
			}

			parameters.add(Map.copyOf(parameter));
		}

		return List.copyOf(parameters);
	}

	private List<Map<String, Object>> _referenceSyntax() {
		String suffix =
			" Append any number of .<property> and [<index>] segments; " +
				"an index can only follow a property or another index.";

		return List.of(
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
	}

	private Map<String, Object> _schemaDocument(
		Map<String, WorkflowFunction> workflowFunctions) {

		List<String> operations = new ArrayList<>(workflowFunctions.keySet());
		operations.sort(Comparator.naturalOrder());

		Map<String, String> nonBlankString = Map.of(
			"type", "string", "pattern", _NON_BLANK_PATTERN);
		Map<String, Object> parameterSchema = new LinkedHashMap<>();

		parameterSchema.put(
			"oneOf",
			List.of(
				Map.of(
					"type", "object",
					"required", List.of("name", "value"),
					"properties",
					Map.of(
						"name", nonBlankString,
						"value", Map.of()),
					"additionalProperties", false),
				Map.of(
					"type", "object",
					"required", List.of("name", "from"),
					"properties",
					Map.of(
						"name", nonBlankString,
						"from",
						Map.of(
							"type", "string",
							"pattern",
							WorkflowReferenceParser.REFERENCE_PATTERN.pattern())),
					"additionalProperties", false)));

		Map<String, Object> schema = new LinkedHashMap<>();

		schema.put("$schema", "https://json-schema.org/draft/2020-12/schema");
		schema.put("$id", "urn:liferay:ldf-workflow:request");
		schema.put("type", "object");
		schema.put("required", List.of("schemaVersion", "steps"));
		schema.put("additionalProperties", false);
		schema.put(
			"properties",
			Map.of(
				"schemaVersion",
				Map.of(
					"type", "string",
					"const", "1.0"),
				"workflowId", Map.of("type", "string"),
				"input", Map.of("type", "object"),
				"steps",
				Map.of(
					"type", "array",
					"minItems", 1,
					"items",
					Map.of(
						"type", "object",
						"required", List.of("id", "operation", "idempotencyKey"),
						"properties",
						Map.of(
							"id",
							Map.of(
								"type", "string",
								"pattern", WorkflowStepDefinition.STEP_ID_PATTERN.pattern()),
							"operation", Map.of("type", "string", "enum", operations),
							"idempotencyKey", nonBlankString,
							"params",
							Map.of("type", "array", "items", parameterSchema),
							"onError",
							Map.of(
								"type", "object",
								"properties",
								Map.of(
									"policy",
									Map.of(
										"type", "string",
										"enum", List.of(WorkflowErrorPolicy.FAIL_FAST.name()))),
								"additionalProperties", false)),
						"additionalProperties", false))));

		return Map.copyOf(schema);
	}

	private WorkflowEngine _workflowEngine(
		Map<String, WorkflowFunction> workflowFunctions) {

		return new WorkflowEngine(
			new MapWorkflowFunctionRegistry(workflowFunctions));
	}

	private Map<String, WorkflowFunction> _workflowFunctions() {
		Map<String, WorkflowFunction> workflowFunctions = new LinkedHashMap<>();

		// In bind order, so the adapter bound last wins and an earlier one is served
		// again when it is unbound.
		for (WorkflowOperationAdapter workflowOperationAdapter :
				_spiWorkflowOperationAdapters) {

			workflowFunctions.put(
				workflowOperationAdapter.operationName(),
				_workflowFunctionFactory.create(workflowOperationAdapter));
		}

		// The taxonomy adapters were the only operations observed to be
		// intermittently unavailable during bundle startup in the integration
		// test environment. Keep the fallback narrowly scoped so we preserve the
		// normal OSGi registration path for all other workflow operations.
		_addFallbackWorkflowFunction(
			workflowFunctions,
			new VocabularyCreateWorkflowOperationAdapter(_vocabularyCreator));
		_addFallbackWorkflowFunction(
			workflowFunctions,
			new CategoryCreateWorkflowOperationAdapter(_categoryCreator));

		return workflowFunctions.entrySet().stream(
		).sorted(
			Map.Entry.comparingByKey()
		).collect(
			LinkedHashMap::new,
			(map, entry) -> map.put(entry.getKey(), entry.getValue()),
			Map::putAll
		);
	}

	private List<String> _operations(WorkflowRequestDto workflowRequestDto) {
		List<String> operations = new ArrayList<>();

		if ((workflowRequestDto == null) ||
			(workflowRequestDto.steps() == null)) {

			return operations;
		}

		for (WorkflowStepDto workflowStepDto : workflowRequestDto.steps()) {
			if (workflowStepDto != null) {
				operations.add(workflowStepDto.operation());
			}
		}

		return operations;
	}

	private void _requirePermission(User user, Collection<String> operations) {
		PermissionChecker permissionChecker = _permissionCheckerFactory.create(
			user);

		String reason = forbiddenReason(
			permissionChecker.isCompanyAdmin(), permissionChecker.isOmniadmin(),
			operations);

		if (reason == null) {
			return;
		}

		throw new ForbiddenException(
			Response.status(
				Response.Status.FORBIDDEN
			).entity(
				Map.of(
					"errors",
					List.of(
						new WorkflowValidationErrorDto(
							"FORBIDDEN", "/", reason)))
			).type(
				MediaType.APPLICATION_JSON
			).build());
	}

	private User _signedInUser(HttpServletRequest httpServletRequest) {
		User user;

		try {
			user = _portal.getUser(httpServletRequest);
		}
		catch (PortalException portalException) {
			throw new NotAuthorizedException(
				portalException.getMessage(), _BASIC_CHALLENGE);
		}

		if ((user == null) || user.isGuestUser()) {
			throw new NotAuthorizedException(
				"Executing a workflow requires a signed-in user.",
				_BASIC_CHALLENGE);
		}

		return user;
	}

	private void _addFallbackWorkflowFunction(
		Map<String, WorkflowFunction> workflowFunctions,
		WorkflowOperationAdapter workflowOperationAdapter) {

		// Only fill gaps. If the adapter is already registered through OSGi,
		// leave that instance in place so the fallback never overrides normal
		// component wiring or hides a wider registration problem.
		workflowFunctions.putIfAbsent(
			workflowOperationAdapter.operationName(),
			_workflowFunctionFactory.create(workflowOperationAdapter));
	}

	private WorkflowPlan _toPlan(WorkflowRequestDto workflowRequestDto) {
		List<WorkflowStepDefinition> stepDefinitions = new ArrayList<>();

		for (WorkflowStepDto workflowStepDto : workflowRequestDto.steps()) {
			stepDefinitions.add(
				new WorkflowStepDefinition(
					workflowStepDto.id(), workflowStepDto.operation(),
					workflowStepDto.idempotencyKey(), _toParameters(workflowStepDto),
					_onErrorPolicy(workflowStepDto.onError())));
		}

		return new WorkflowPlan(
			new com.liferay.support.tools.workflow.WorkflowDefinition(
				workflowRequestDto.schemaVersion(), workflowRequestDto.workflowId(),
				(workflowRequestDto.input() == null) ? Map.of() :
					Collections.unmodifiableMap(
						new LinkedHashMap<>(workflowRequestDto.input())),
				stepDefinitions));
	}

	private List<WorkflowParameter> _toParameters(WorkflowStepDto workflowStepDto) {
		if ((workflowStepDto.params() == null) || workflowStepDto.params().isEmpty()) {
			return List.of();
		}

		List<WorkflowParameter> workflowParameters = new ArrayList<>();

		for (WorkflowParameterDto workflowParameterDto : workflowStepDto.params()) {
			workflowParameters.add(
				new WorkflowParameter(
					workflowParameterDto.name(),
					(workflowParameterDto.from() != null) ?
						new WorkflowReferenceValue(
							_workflowReferenceParser.parse(workflowParameterDto.from())) :
						new WorkflowLiteralValue(workflowParameterDto.value())));
		}

		return List.copyOf(workflowParameters);
	}

	private List<WorkflowValidationErrorDto> _toValidationErrorDtos(
		List<WorkflowValidationError> workflowValidationErrors) {

		List<WorkflowValidationErrorDto> workflowValidationErrorDtos =
			new ArrayList<>(workflowValidationErrors.size());

		for (WorkflowValidationError workflowValidationError :
				workflowValidationErrors) {

			workflowValidationErrorDtos.add(
				new WorkflowValidationErrorDto(
					workflowValidationError.code(), workflowValidationError.path(),
					workflowValidationError.message()));
		}

		return List.copyOf(workflowValidationErrorDtos);
	}

	private ValidationResult _validatedPlan(
		WorkflowRequestDto workflowRequestDto, WorkflowEngine workflowEngine,
		Map<String, WorkflowFunction> workflowFunctions) {

		List<WorkflowValidationErrorDto> errors = _validateRequest(
			workflowRequestDto, workflowFunctions);

		if (!errors.isEmpty()) {
			return new ValidationResult(null, errors);
		}

		WorkflowPlan workflowPlan = _toPlan(workflowRequestDto);
		List<WorkflowValidationErrorDto> semanticErrors = _toValidationErrorDtos(
			workflowEngine.validate(workflowPlan));

		if (!semanticErrors.isEmpty()) {
			return new ValidationResult(workflowPlan, semanticErrors);
		}

		return new ValidationResult(workflowPlan, List.of());
	}

	private List<WorkflowValidationErrorDto> _validateRequest(
		WorkflowRequestDto workflowRequestDto,
		Map<String, WorkflowFunction> workflowFunctions) {

		List<WorkflowValidationErrorDto> errors = new ArrayList<>();

		if (workflowRequestDto == null) {
			errors.add(
				new WorkflowValidationErrorDto(
					"REQUEST_REQUIRED", "/",
					"Workflow request is required."));

			return List.copyOf(errors);
		}

		if ((workflowRequestDto.schemaVersion() == null) ||
			workflowRequestDto.schemaVersion().isBlank()) {

			errors.add(
				new WorkflowValidationErrorDto(
					"SCHEMA_VERSION_REQUIRED", "/schemaVersion",
					"schemaVersion is required."));
		}
		else if (!workflowRequestDto.schemaVersion().equals("1.0")) {
			errors.add(
				new WorkflowValidationErrorDto(
					"SCHEMA_VERSION_UNSUPPORTED", "/schemaVersion",
					"Unsupported schemaVersion: " +
						workflowRequestDto.schemaVersion()));
		}

		if ((workflowRequestDto.steps() == null) || workflowRequestDto.steps().isEmpty()) {
			errors.add(
				new WorkflowValidationErrorDto(
					"STEPS_REQUIRED", "/steps", "At least one step is required."));

			return List.copyOf(errors);
		}

		for (int i = 0; i < workflowRequestDto.steps().size(); i++) {
			_validateStep(
				workflowRequestDto.steps().get(i), "/steps/" + i,
				workflowFunctions, errors);
		}

		return List.copyOf(errors);
	}

	private void _validateStep(
		WorkflowStepDto workflowStepDto, String stepPath,
		Map<String, WorkflowFunction> workflowFunctions,
		List<WorkflowValidationErrorDto> errors) {

		if (workflowStepDto == null) {
			errors.add(
				new WorkflowValidationErrorDto(
					"STEP_REQUIRED", stepPath,
					"A workflow step is required."));

			return;
		}

		if ((workflowStepDto.id() == null) || workflowStepDto.id().isBlank()) {
			errors.add(
				new WorkflowValidationErrorDto(
					"STEP_ID_REQUIRED", stepPath + "/id",
					"Step id is required."));
		}
		else if (!WorkflowStepDefinition.STEP_ID_PATTERN.matcher(
					workflowStepDto.id()
				).matches()) {

			errors.add(
				new WorkflowValidationErrorDto(
					"STEP_ID_INVALID", stepPath + "/id",
					"Step id must contain only letters, digits, hyphens, or underscores."));
		}

		String operation = workflowStepDto.operation();
		WorkflowFunction workflowFunction = null;

		if ((operation == null) || operation.isBlank()) {
			errors.add(
				new WorkflowValidationErrorDto(
					"STEP_OPERATION_REQUIRED", stepPath + "/operation",
					"Step operation is required."));
		}
		else {
			workflowFunction = workflowFunctions.get(operation);
		}

		if ((workflowStepDto.idempotencyKey() == null) ||
			workflowStepDto.idempotencyKey().isBlank()) {

			errors.add(
				new WorkflowValidationErrorDto(
					"STEP_IDEMPOTENCY_KEY_REQUIRED",
					stepPath + "/idempotencyKey",
					"Step idempotencyKey is required."));
		}

		if (workflowStepDto.params() == null) {
			return;
		}

		for (int j = 0; j < workflowStepDto.params().size(); j++) {
			_validateParameter(
				workflowStepDto.params().get(j), stepPath + "/params/" + j,
				workflowFunction, errors);
		}
	}

	private void _validateParameter(
		WorkflowParameterDto workflowParameterDto, String parameterPath,
		WorkflowFunction workflowFunction, List<WorkflowValidationErrorDto> errors) {

		if (workflowParameterDto == null) {
			errors.add(
				new WorkflowValidationErrorDto(
					"STEP_PARAMETER_REQUIRED", parameterPath,
					"A workflow parameter is required."));

			return;
		}

		String name = workflowParameterDto.name();

		if ((name == null) || name.isBlank()) {
			errors.add(
				new WorkflowValidationErrorDto(
					"STEP_PARAMETER_NAME_REQUIRED", parameterPath + "/name",
					"Parameter name is required."));
		}
		else if ((workflowFunction instanceof DefaultWorkflowFunction
					defaultWorkflowFunction) &&
				 !_isDeclaredParameter(
					 defaultWorkflowFunction.descriptor(), name)) {

			errors.add(
				new WorkflowValidationErrorDto(
					"UNKNOWN_PARAMETER", parameterPath + "/name",
					"Unknown parameter: " + name));
		}

		String from = workflowParameterDto.from();

		if (from == null) {
			return;
		}

		if (workflowParameterDto.value() != null) {
			errors.add(
				new WorkflowValidationErrorDto(
					"STEP_PARAMETER_VALUE_AND_FROM", parameterPath,
					"A parameter must have either value or from, not both."));
		}

		if (from.isBlank()) {
			errors.add(
				new WorkflowValidationErrorDto(
					"STEP_PARAMETER_FROM_INVALID", parameterPath + "/from",
					"from must not be blank."));

			return;
		}

		try {
			_workflowReferenceParser.parse(from);
		}
		catch (IllegalArgumentException illegalArgumentException) {
			errors.add(
				new WorkflowValidationErrorDto(
					"STEP_PARAMETER_FROM_INVALID", parameterPath + "/from",
					illegalArgumentException.getMessage()));
		}
	}

	private WorkflowErrorPolicy _onErrorPolicy(WorkflowOnErrorDto workflowOnErrorDto) {
		if ((workflowOnErrorDto == null) || (workflowOnErrorDto.policy() == null)) {
			return WorkflowErrorPolicy.FAIL_FAST;
		}

		return workflowOnErrorDto.policy();
	}

	@Reference
	private Portal _portal;

	@Reference
	private PermissionCheckerFactory _permissionCheckerFactory;

	@Reference
	private CategoryCreator _categoryCreator;

	@Reference
	private VocabularyCreator _vocabularyCreator;

	private final WorkflowFunctionFactory _workflowFunctionFactory =
		new WorkflowFunctionFactory();
	private final WorkflowReferenceParser _workflowReferenceParser =
		new WorkflowReferenceParser();
	private final List<WorkflowOperationAdapter> _spiWorkflowOperationAdapters =
		new CopyOnWriteArrayList<>();

	private record ValidationResult(
		WorkflowPlan plan,
		List<WorkflowValidationErrorDto> errors) {
	}

}
