package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.liferay.blogs.model.BlogsEntry;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.model.Role;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.BatchSpec;
import com.liferay.support.tools.service.BlogsBatchSpec;
import com.liferay.support.tools.service.BlogsCreator;
import com.liferay.support.tools.service.CompanyCreator;
import com.liferay.support.tools.service.CompanyScopedIds;
import com.liferay.support.tools.service.LayoutCreator;
import com.liferay.support.tools.service.MBReplyBatchSpec;
import com.liferay.support.tools.service.MBReplyCreator;
import com.liferay.support.tools.service.MBThreadBatchSpec;
import com.liferay.support.tools.service.MBThreadCreator;
import com.liferay.support.tools.service.RoleCreator;
import com.liferay.support.tools.service.RoleType;
import com.liferay.support.tools.service.SiteCreator;
import com.liferay.support.tools.service.SiteMembershipType;
import com.liferay.support.tools.service.WebContentBatchSpec;
import com.liferay.support.tools.service.WebContentCreator;
import com.liferay.support.tools.service.WebContentPerSiteResult;
import com.liferay.support.tools.service.usecase.SiteCreateUseCase;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestJsonObjects;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ResourceCommandDefaultsTest {

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"  ", " , \r\n , "})
	void blogsPassesEmptyTrackbacksForMissingOrBlankInput(String input)
		throws Exception {

		_assertTrackbacks(input, new String[0]);
	}

	@ParameterizedTest
	@ValueSource(strings = {"a\nb, c", " , a \r\n \r\n b,,  , c , "})
	void blogsSplitsTrimsAndDropsEmptyTrackbacks(String input)
		throws Exception {

		_assertTrackbacks(input, new String[] {"a", "b", "c"});
	}

	@Test
	void companyDefaultsToActive() throws Exception {
		_assertCompany(_data(), true, 1);
	}

	@Test
	void companyPassesInactiveToCreator() throws Exception {
		_assertCompany(_data().put("active", false), false, 1);
	}

	@Test
	void companyPassesTrimmedCountToCreator() throws Exception {
		_assertCompany(_data().put("count", " 5 "), true, 5);
	}

	@Test
	void layoutDefaultsToPortlet() throws Exception {
		_assertLayout(_data(), "portlet");
	}

	@Test
	void layoutPassesContentTypeToCreator() throws Exception {
		_assertLayout(_data().put("type", "content"), "content");
	}

	@Test
	void mbReplyDefaultsBodyFormatAndLocale() throws Exception {
		_assertMBReply(_data(), "This is a test reply.", "html", "en_US");
	}

	@Test
	void mbReplyPassesBodyFormatAndLocaleToCreator() throws Exception {
		JSONObject data = _data();

		data.put("body", "Reply text");
		data.put("format", "bbcode");
		data.put("locale", "ja_JP");

		_assertMBReply(data, "Reply text", "bbcode", "ja_JP");
	}

	@Test
	void mbThreadDefaultsBodyAndFormat() throws Exception {
		_assertMBThread(_data(), 1, "This is a test message.", "html");
	}

	@Test
	void mbThreadPassesRootCategoryToCreator() throws Exception {
		_assertMBThread(_data(), 0, "This is a test message.", "html");
	}

	@Test
	void mbThreadPassesBodyAndFormatToCreator() throws Exception {
		JSONObject data = _data();

		data.put("body", "Thread text");
		data.put("format", "bbcode");

		_assertMBThread(data, 1, "Thread text", "bbcode");
	}

	@Test
	void roleDefaultsToRegularWithEmptyDescription() throws Exception {
		_assertRole(_data(), RoleType.REGULAR, "");
	}

	@Test
	void rolePassesSiteTypeAndDescriptionToCreator() throws Exception {
		JSONObject data = _data();

		data.put("roleType", "site");
		data.put("description", "Site editor");

		_assertRole(data, RoleType.SITE, "Site editor");
	}

	@Test
	void siteDefaultsToOpenManualMembershipAndActive() throws Exception {
		_assertSite(_data(), SiteMembershipType.OPEN, true, true);
	}

	@ParameterizedTest
	@CsvSource({"manualMembership, false, true", "active, true, false"})
	void sitePassesRestrictedMembershipAndOneFalseFlagToCreator(
			String key, boolean expectedManualMembership,
			boolean expectedActive)
		throws Exception {

		JSONObject data = _data();

		data.put("membershipType", "restricted");
		data.put(key, false);

		_assertSite(
			data, SiteMembershipType.RESTRICTED, expectedManualMembership,
			expectedActive);
	}

	@Test
	void wcmDefaultsToNeverExpireAndNeverReview() throws Exception {
		_assertWcm(_data(), true, true);
	}

	@ParameterizedTest
	@CsvSource({"neverExpire, false, true", "neverReview, true, false"})
	void wcmPassesOneFalseFlagToCreator(
			String key, boolean expectedNeverExpire,
			boolean expectedNeverReview)
		throws Exception {

		_assertWcm(
			_data().put(key, false), expectedNeverExpire, expectedNeverReview);
	}

	private void _assertCompany(
			JSONObject data, boolean expectedActive, int expectedCount)
		throws Exception {

		CompanyCreator creator = new CompanyCreator() {

			@Override
			public BatchResult<Company> create(
				int count, String webId, String virtualHostname, String mx,
				int maxUsers, boolean active, ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertEquals(expectedActive, active, "active"),
						() -> assertEquals(expectedCount, count, "count")));
			}

		};

		data.put("webId", "example.com");
		data.put("virtualHostname", "example.com");
		data.put("mx", "example.com");

		_support.serve(
			new CompanyResourceCommand(), "_companyCreator", creator, data);
	}

	private void _assertLayout(
			JSONObject data, String expectedType)
		throws Exception {

		LayoutCreator creator = new LayoutCreator() {

			@Override
			public BatchResult<Layout> create(
				long userId, BatchSpec batchSpec, long groupId, String type,
				boolean privateLayout, boolean hidden,
				ProgressCallback progress) {

				return _support.capture(() -> assertEquals(expectedType, type));
			}

		};

		_support.serve(
			new LayoutResourceCommand(), "_layoutCreator", creator, data);
	}

	private void _assertMBReply(
			JSONObject data, String expectedBody, String expectedFormat,
			String expectedLocale)
		throws Exception {

		MBReplyCreator creator = new MBReplyCreator() {

			@Override
			public BatchResult<MBMessage> create(
				long userId, MBReplyBatchSpec spec, ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertEquals(expectedBody, spec.body()),
						() -> assertEquals(expectedFormat, spec.format()),
						() -> assertEquals(expectedLocale, spec.locale())));
			}

		};

		_support.serve(
			new MBReplyResourceCommand(), "_mbReplyCreator", creator,
			data.put("threadId", "1"));
	}

	private void _assertMBThread(
			JSONObject data, long categoryId, String expectedBody,
			String expectedFormat)
		throws Exception {

		MBThreadCreator creator = new MBThreadCreator() {

			@Override
			public BatchResult<MBMessage> create(
				long userId, MBThreadBatchSpec spec,
				ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertEquals(expectedBody, spec.body()),
						() -> assertEquals(expectedFormat, spec.format()),
						() -> assertEquals(categoryId, spec.categoryId())));
			}

		};

		_support.serve(
			new MBThreadResourceCommand(), "_mbThreadCreator", creator,
			data.put("categoryId", String.valueOf(categoryId)));
	}

	private void _assertRole(
			JSONObject data, RoleType expectedRoleType,
			String expectedDescription)
		throws Exception {

		RoleCreator creator = new RoleCreator() {

			@Override
			public BatchResult<Role> create(
				long userId, BatchSpec batchSpec, RoleType roleType,
				String description, ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertEquals(expectedRoleType, roleType),
						() -> assertEquals(expectedDescription, description)));
			}

		};

		_support.serve(
			new RoleResourceCommand(), "_roleCreator", creator, data);
	}

	private void _assertSite(
			JSONObject data, SiteMembershipType expectedMembershipType,
			boolean expectedManualMembership, boolean expectedActive)
		throws Exception {

		SiteCreator creator = new SiteCreator() {

			@Override
			public BatchResult<Group> create(
				long userId, long companyId, BatchSpec batchSpec,
				SiteMembershipType membershipType, long parentGroupId,
				long siteTemplateId, boolean manualMembership,
				boolean inheritContent, boolean active, String description,
				long publicLayoutSetPrototypeId,
				long privateLayoutSetPrototypeId, ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertEquals(
							expectedMembershipType, membershipType),
						() -> assertEquals(
							expectedManualMembership, manualMembership,
							"manualMembership"),
						() -> assertEquals(expectedActive, active, "active")));
			}

		};

		SiteCreateUseCase useCase = new SiteCreateUseCase();

		_support.inject(useCase, "_siteCreator", creator);
		_support.serve(
			new SiteResourceCommand(), "_siteCreateUseCase", useCase, data);
	}

	private void _assertWcm(
			JSONObject data, boolean expectedNeverExpire,
			boolean expectedNeverReview)
		throws Exception {

		data.put("baseArticle", "body");

		WebContentCreator creator = new WebContentCreator() {

			@Override
			public BatchResult<WebContentPerSiteResult> create(
				long userId, WebContentBatchSpec spec,
				ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertEquals(
							expectedNeverExpire, spec.neverExpire(),
							"neverExpire"),
						() -> assertEquals(
							expectedNeverReview, spec.neverReview(),
							"neverReview")));
			}

		};

		_support.serve(
			new WcmResourceCommand(), "_webContentCreator", creator,
			data.put("locales", "en_US"));
	}

	private void _assertTrackbacks(String input, String[] expected)
		throws Exception {

		BlogsResourceCommand command = new BlogsResourceCommand();

		_support.inject(
			command, "_companyScopedIds",
			new CompanyScopedIds() {

				@Override
				public void user(long companyId, String parameter, long userId) {
				}

			});

		BlogsCreator creator = new BlogsCreator() {

			@Override
			public BatchResult<BlogsEntry> create(
				long userId, BlogsBatchSpec spec, ProgressCallback progress) {

				return _support.capture(
					() -> assertArrayEquals(expected, spec.trackbackURLs()));
			}

		};

		JSONObject data = _data();

		data.put("content", "Blog content");

		if (input != null) {
			data.put("trackbackURLs", input);
		}

		_support.serve(command, "_blogsCreator", creator, data);
	}

	private JSONObject _data() {
		JSONObject data = TestJsonObjects.object();

		data.put("baseName", "test");
		data.put("count", "1");
		data.put("groupId", "1");

		return data;
	}

	private final ResourceCommandTestSupport _support =
		new ResourceCommandTestSupport();

}
