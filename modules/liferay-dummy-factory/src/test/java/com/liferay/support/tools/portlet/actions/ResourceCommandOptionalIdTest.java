package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.liferay.message.boards.model.MBMessage;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Organization;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCResourceCommand;
import com.liferay.portal.kernel.repository.model.FileEntry;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.BatchSpec;
import com.liferay.support.tools.service.DocumentBatchSpec;
import com.liferay.support.tools.service.DocumentCreator;
import com.liferay.support.tools.service.MBThreadBatchSpec;
import com.liferay.support.tools.service.MBThreadCreator;
import com.liferay.support.tools.service.OrganizationCreator;
import com.liferay.support.tools.service.SiteMembershipType;
import com.liferay.support.tools.service.UserBatchSpec;
import com.liferay.support.tools.service.WebContentBatchSpec;
import com.liferay.support.tools.service.WebContentCreator;
import com.liferay.support.tools.service.WebContentPerSiteResult;
import com.liferay.support.tools.service.usecase.SiteCreateUseCase;
import com.liferay.support.tools.service.usecase.SiteItemResult;
import com.liferay.support.tools.service.usecase.UserCreateUseCase;
import com.liferay.support.tools.service.usecase.UserItemResult;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestJsonObjects;

import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ResourceCommandOptionalIdTest extends ResourceCommandTestSupport {

	@ParameterizedTest(name = "{0}.{1} = [{2}]")
	@MethodSource("_cases")
	void parsesOptionalId(
			String command, String field, Object value, Long expected)
		throws Exception {

		JSONObject data = TestJsonObjects.object();

		data.put("baseName", "Foo");
		data.put("count", 1);
		data.put("groupId", 20L);

		if (value != null) {
			data.put(field, value);
		}

		_field = field;
		_expected = expected;

		switch (command) {
			case "Organization" -> _check(
				new OrganizationResourceCommand(), "_organizationCreator",
				new StubOrganizationCreator(), data);
			case "Site" -> {
				data.put("membershipType", "open");

				_check(
					new SiteResourceCommand(), "_siteCreateUseCase",
					new StubSiteUseCase(), data);
			}
			case "User" -> {
				data.put("emailDomain", "example.com");
				data.put("password", "test");

				_check(
					new UserResourceCommand(), "_userCreateUseCase",
					new StubUserUseCase(), data);
			}
			case "Document" -> {
				data.put("uploadedFiles", "report.pdf");

				_check(
					new DocumentResourceCommand(), "_documentCreator",
					new StubDocumentCreator(), data);
			}
			case "MBThread" -> _check(
				new MBThreadResourceCommand(), "_mbThreadCreator",
				new StubThreadCreator(), data);
			case "Wcm" -> {
				data.put("baseArticle", "body");
				data.put("groupIds", "20");
				data.put("locales", "en_US");

				_check(
					new WcmResourceCommand(), "_webContentCreator",
					new StubWebContentCreator(), data);
			}
			default -> throw new AssertionError(command);
		}
	}

	private static Stream<Arguments> _cases() {
		return Stream.of(
			_ids("Organization", "parentOrganizationId"),
			_ids("Site", "parentGroupId"),
			_ids("Site", "siteTemplateId"),
			_ids("Site", "publicLayoutSetPrototypeId"),
			_ids("Site", "privateLayoutSetPrototypeId"),
			_ids("User", "publicLayoutSetPrototypeId"),
			_ids("User", "privateLayoutSetPrototypeId"),
			_ids("Document", "folderId"),
			_ids("MBThread", "categoryId"),
			_ids("Wcm", "folderId"),
			_ids("Wcm", "ddmStructureId"),
			_ids("Wcm", "ddmTemplateId"),
			Stream.of(
				Arguments.of("Wcm", "folderId", "-1", -1L),
				Arguments.of("Wcm", "ddmStructureId", "-1", -1L),
				Arguments.of("Wcm", "ddmTemplateId", "-1", -1L))
		).flatMap(stream -> stream);
	}

	private void _check(
			MVCResourceCommand command, String name, Object stub,
			JSONObject data)
		throws Exception {

		if (_expected == null) {
			assertRejected(
				command, name, stub, data, _field + " must be a long");
		}
		else {
			serve(command, name, stub, data);
		}
	}

	private static Stream<Arguments> _ids(String command, String field) {
		return Stream.of(
			Arguments.of(command, field, "invalid", null),
			Arguments.of(command, field, "0.9", null),
			Arguments.of(command, field, "", 0L),
			Arguments.of(command, field, "  ", 0L),
			Arguments.of(command, field, null, 0L),
			Arguments.of(command, field, "0", 0L),
			Arguments.of(command, field, "4294967301", 4294967301L),
			Arguments.of(command, field, 4294967301L, 4294967301L),
			Arguments.of(command, field, " 5 ", 5L),
			Arguments.of(command, field, "5", 5L));
	}

	private Long _expected;
	private String _field;

	private class StubDocumentCreator extends DocumentCreator {

		@Override
		public BatchResult<FileEntry> create(
			long userId, DocumentBatchSpec spec, ProgressCallback progress) {

			return capture(() -> assertEquals(_expected, spec.folderId()));
		}

	}

	private class StubOrganizationCreator extends OrganizationCreator {

		@Override
		public BatchResult<Organization> create(
			long userId, BatchSpec batch, long parentOrganizationId,
			boolean site, ProgressCallback progress) {

			return capture(() -> assertEquals(_expected, parentOrganizationId));
		}

	}

	private class StubSiteUseCase extends SiteCreateUseCase {

		@Override
		public BatchResult<SiteItemResult> create(
			long userId, long companyId, BatchSpec batch,
			SiteMembershipType membershipType, long parentGroupId,
			long siteTemplateId, boolean manualMembership,
			boolean inheritContent, boolean active, String description,
			long publicId, long privateId, ProgressCallback progress) {

			Map<String, Long> ids = Map.of(
				"parentGroupId", parentGroupId,
				"siteTemplateId", siteTemplateId,
				"publicLayoutSetPrototypeId", publicId,
				"privateLayoutSetPrototypeId", privateId);

			return capture(() -> assertEquals(_expected, ids.get(_field)));
		}

	}

	private class StubThreadCreator extends MBThreadCreator {

		@Override
		public BatchResult<MBMessage> create(
			long userId, MBThreadBatchSpec spec, ProgressCallback progress) {

			return capture(() -> assertEquals(_expected, spec.categoryId()));
		}

	}

	private class StubUserUseCase extends UserCreateUseCase {

		@Override
		public BatchResult<UserItemResult> create(
			long userId, long companyId, UserBatchSpec spec,
			ProgressCallback progress) {

			Map<String, Long> ids = Map.of(
				"publicLayoutSetPrototypeId", spec.publicLayoutSetPrototypeId(),
				"privateLayoutSetPrototypeId",
				spec.privateLayoutSetPrototypeId());

			return capture(() -> assertEquals(_expected, ids.get(_field)));
		}

	}

	private class StubWebContentCreator extends WebContentCreator {

		@Override
		public BatchResult<WebContentPerSiteResult> create(
			long userId, WebContentBatchSpec spec, ProgressCallback progress) {

			Map<String, Long> ids = Map.of(
				"folderId", spec.folderId(),
				"ddmStructureId", spec.ddmStructureId(),
				"ddmTemplateId", spec.ddmTemplateId());

			return capture(() -> assertEquals(_expected, ids.get(_field)));
		}

	}

}
