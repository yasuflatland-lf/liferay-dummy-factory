package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.repository.model.FileEntry;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.CompanyCreator;
import com.liferay.support.tools.service.DocumentBatchSpec;
import com.liferay.support.tools.service.DocumentCreator;
import com.liferay.support.tools.service.UserBatchSpec;
import com.liferay.support.tools.service.WebContentBatchSpec;
import com.liferay.support.tools.service.WebContentCreator;
import com.liferay.support.tools.service.WebContentMode;
import com.liferay.support.tools.service.WebContentPerSiteResult;
import com.liferay.support.tools.service.usecase.UserCreateUseCase;
import com.liferay.support.tools.service.usecase.UserItemResult;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestJsonObjects;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ResourceCommandInputTest {

	@ParameterizedTest
	@CsvSource({
		"2147483648, count must be less than or equal to 1000",
		"123456789012345678901234567890, count must be less than or equal to 1000",
		"-2147483649, count must be greater than 0",
		"abc, count must be greater than 0"
	})
	void rejectsInvalidCount(String count, String error) throws Exception {
		CompanyCreator creator = new CompanyCreator() {

			@Override
			public BatchResult<Company> create(
				int count, String webId, String virtualHostname, String mx,
				int maxUsers, boolean active, ProgressCallback progress) {

				return _support.capture(() -> {});
			}

		};

		JSONObject data = TestJsonObjects.object();

		data.put("count", count);
		data.put("webId", "example.com");
		data.put("virtualHostname", "example.com");
		data.put("mx", "example.com");

		assertAll(
			"count " + count,
			() -> _support.assertRejected(
				new CompanyResourceCommand(), "_companyCreator", creator, data,
				error),
			() -> _assertWcmRejected(_data().put("count", count), error));
	}

	@ParameterizedTest
	@MethodSource("_malformedIntegers")
	void wcmRejectsMalformedIntegers(String key, String value) throws Exception {
		_assertWcmRejected(_data().put(key, value), key + " must be an integer");
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"  "})
	void wcmDefaultsMissingOrBlankIntegers(String value) throws Exception {
		JSONObject data = _data();

		if (value != null) {
			for (String key : _INTEGER_KEYS) {
				data.put(key, value);
			}
		}

		_support.serve(
			new WcmResourceCommand(), "_webContentCreator",
			_creator(
				spec -> {
					assertEquals(WebContentMode.SIMPLE, spec.mode());
					assertEquals(5, spec.titleWords());
					assertEquals(3, spec.totalParagraphs());
					assertEquals(3, spec.randomAmount());
				}),
			data);
	}

	@ParameterizedTest
	@CsvSource({
		"0, baseArticle, '  ', baseArticle is required when createContentsType is 0",
		"1, titleWords, 0, titleWords must be greater than 0"
	})
	void wcmRejectsInvalidModeInput(
			int mode, String key, String value, String error)
		throws Exception {

		_assertWcmRejected(
			_data().put("createContentsType", mode).put(key, value), error);
	}

	@Test
	void documentPreservesCommasInUploadedFileArray() throws Exception {
		_assertUploadedFiles(
			_data().put(
				"uploadedFiles",
				TestJsonObjects.array().put("Q1,Q2.csv").put("c.pdf")),
			"Q1,Q2.csv", "c.pdf");
	}

	@Test
	void documentSplitsScalarUploadedFiles() throws Exception {
		_assertUploadedFiles(
			_data().put("uploadedFiles", " a.txt, ,c.pdf "), "a.txt", "c.pdf");
	}

	@Test
	void documentPassesEmptyArrayForMissingUploadedFiles() throws Exception {
		_assertUploadedFiles(_data());
	}

	@Test
	void documentRejectsInvalidUploadedFileEntry() throws Exception {
		_support.assertRejected(
			new DocumentResourceCommand(), "_documentCreator",
			_documentCreator(spec -> {}),
			_data().put("groupId", "20").put(
				"uploadedFiles", TestJsonObjects.array().put("a.txt").put(" ")),
			"uploadedFiles entries must be non-blank strings");
	}

	@Test
	void userPassesRoleAndTargetIdsUnchanged() throws Exception {
		UserCreateUseCase useCase = new UserCreateUseCase() {

			@Override
			public BatchResult<UserItemResult> create(
				long creatorUserId, long companyId, UserBatchSpec spec,
				ProgressCallback progress) {

				return _support.capture(
					() -> {
						assertArrayEquals(new long[] {12, 11}, spec.organizationIds());
						assertArrayEquals(new long[] {22, 21}, spec.roleIds());
						assertArrayEquals(new long[] {32, 31}, spec.siteRoleIds());
						assertArrayEquals(new long[] {42, 41}, spec.orgRoleIds());
						assertArrayEquals(new long[] {52, 51}, spec.groupIds());
					});
			}

		};

		JSONObject data = TestJsonObjects.object();

		data.put("count", "1");
		data.put("baseName", "testuser");
		data.put("organizationIds", TestJsonObjects.array().put(12).put(11));
		data.put("roleIds", TestJsonObjects.array().put(22).put(21));
		data.put("siteRoleIds", TestJsonObjects.array().put(32).put(31));
		data.put("orgRoleIds", TestJsonObjects.array().put(42).put(41));
		data.put("groupIds", TestJsonObjects.array().put(52).put(51));

		_support.serve(
			new UserResourceCommand(), "_userCreateUseCase", useCase, data);
	}

	@Test
	void wcmRejectsUnknownMode() throws Exception {
		_assertWcmRejected(
			_data().put("createContentsType", 3), "Unknown createContentsType: 3");
	}

	@Test
	void wcmPassesStructureTemplateMode() throws Exception {
		JSONObject data = _data().put("createContentsType", 2);

		data.put("ddmStructureId", 40L);
		data.put("ddmTemplateId", 50L);

		_support.serve(
			new WcmResourceCommand(), "_webContentCreator",
			_creator(
				spec -> assertEquals(WebContentMode.STRUCTURE_TEMPLATE, spec.mode())),
			data);
	}

	@Test
	void wcmRejectsInvalidGroupIdToken() throws Exception {
		_assertWcmRejected(
			_data().put("groupIds", "20,abc"),
			"groupIds entries must be positive");
	}

	@Test
	void wcmRejectsZeroInGroupIdArray() throws Exception {
		_assertWcmRejected(
			_data().put("groupIds", TestJsonObjects.array().put(20).put(0)),
			"groupIds entries must be positive");
	}

	@Test
	void wcmRejectsEmptyGroupIdArray() throws Exception {
		_assertWcmRejected(
			_data().put("groupIds", TestJsonObjects.array()).put("groupId", "5"),
			"groupIds must contain at least one positive group id");
	}

	@Test
	void wcmRejectsCommaOnlyGroupIdsDespiteLegacyGroupId() throws Exception {
		_assertWcmRejected(
			_data().put("groupIds", " , ").put("groupId", "20"),
			"groupIds must contain at least one positive group id");
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"  "})
	void wcmUsesLegacyGroupIdForMissingOrBlankGroupIds(String groupIds)
		throws Exception {

		JSONObject data = _data().put("groupId", "20");

		if (groupIds == null) {
			data.remove("groupIds");
		}
		else {
			data.put("groupIds", groupIds);
		}

		_support.serve(
			new WcmResourceCommand(), "_webContentCreator",
			_creator(
				spec -> assertArrayEquals(new long[] {20}, spec.groupIds())),
			data);
	}

	@Test
	void wcmDropsBlankGroupIdTokens() throws Exception {
		_support.serve(
			new WcmResourceCommand(), "_webContentCreator",
			_creator(
				spec -> assertArrayEquals(new long[] {20, 21}, spec.groupIds())),
			_data().put("groupIds", "20, ,21"));
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"  ", " , "})
	void wcmPassesEmptyLocalesForMissingOrBlankLocales(String locales)
		throws Exception {

		JSONObject data = _data().put(
			"groupIds", TestJsonObjects.array().put(20).put(21));

		if (locales != null) {
			data.put("locales", locales);
		}

		_support.serve(
			new WcmResourceCommand(), "_webContentCreator",
			_creator(
				spec -> {
					assertArrayEquals(new long[] {20, 21}, spec.groupIds());
					assertArrayEquals(new String[0], spec.locales());
				}),
			data);
	}

	@Test
	void wcmTrimsAndDropsBlankLocales() throws Exception {
		_support.serve(
			new WcmResourceCommand(), "_webContentCreator",
			_creator(
				spec -> assertArrayEquals(
					new String[] {"en_US", "ja_JP"}, spec.locales())),
			_data().put("locales", " en_US, ,ja_JP "));
	}

	@Test
	void wcmPreservesCommasInLocaleArray() throws Exception {
		_support.serve(
			new WcmResourceCommand(), "_webContentCreator",
			_creator(
				spec -> assertArrayEquals(
					new String[] {"en_US,ja_JP", "fr_FR"}, spec.locales())),
			_data().put(
				"locales", TestJsonObjects.array().put("en_US,ja_JP").put("fr_FR")));
	}

	@Test
	void wcmRejectsInvalidLocaleEntry() throws Exception {
		_assertWcmRejected(
			_data().put("locales", TestJsonObjects.array().put("en_US").put(42)),
			"locales entries must be non-blank strings");
	}

	private static Stream<Arguments> _malformedIntegers() {
		return _INTEGER_KEYS.stream().flatMap(
			key -> Stream.of("abc", "1.5", "2147483648").map(
				value -> Arguments.of(key, value)));
	}

	private void _assertUploadedFiles(JSONObject data, String... expected)
		throws Exception {

		_support.serve(
			new DocumentResourceCommand(), "_documentCreator",
			_documentCreator(
				spec -> assertArrayEquals(expected, spec.uploadedFiles())),
			data.put("groupId", "20"));
	}

	private void _assertWcmRejected(JSONObject data, String error)
		throws Exception {

		_support.assertRejected(
			new WcmResourceCommand(), "_webContentCreator", _creator(spec -> {}),
			data, error);
	}

	private WebContentCreator _creator(Consumer<WebContentBatchSpec> check) {
		return new WebContentCreator() {

			@Override
			public BatchResult<WebContentPerSiteResult> create(
				long userId, WebContentBatchSpec spec,
				ProgressCallback progress) {

				return _support.capture(() -> check.accept(spec));
			}

		};
	}

	private JSONObject _data() {
		JSONObject data = TestJsonObjects.object();

		data.put("baseArticle", "body");
		data.put("baseName", "test");
		data.put("count", "1");
		data.put("groupIds", "20");

		return data;
	}

	private DocumentCreator _documentCreator(Consumer<DocumentBatchSpec> check) {
		return new DocumentCreator() {

			@Override
			public BatchResult<FileEntry> create(
				long userId, DocumentBatchSpec spec, ProgressCallback progress) {

				return _support.capture(() -> check.accept(spec));
			}

		};
	}

	private static final List<String> _INTEGER_KEYS = List.of(
		"createContentsType", "titleWords", "totalParagraphs", "randomAmount");

	private final ResourceCommandTestSupport _support =
		new ResourceCommandTestSupport();

}
