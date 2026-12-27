package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.blogs.model.BlogsEntry;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Company;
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
import com.liferay.support.tools.service.SiteMembershipType;
import com.liferay.support.tools.service.WebContentBatchSpec;
import com.liferay.support.tools.service.WebContentCreator;
import com.liferay.support.tools.service.WebContentPerSiteResult;
import com.liferay.support.tools.service.usecase.SiteCreateUseCase;
import com.liferay.support.tools.service.usecase.SiteItemResult;
import com.liferay.support.tools.utils.ProgressCallback;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
		CompanyCreator creator = new CompanyCreator() {

			@Override
			public BatchResult<Company> create(
				int count, String webId, String virtualHostname, String mx,
				int maxUsers, boolean active, ProgressCallback progress) {

				return _support.capture(() -> assertTrue(active, "active"));
			}

		};

		JSONObject data = _data();

		data.put("webId", "example.com");
		data.put("virtualHostname", "example.com");
		data.put("mx", "example.com");

		_support.serve(
			new CompanyResourceCommand(), "_companyCreator", creator, data);
	}

	@Test
	void layoutDefaultsToPortlet() throws Exception {
		LayoutCreator creator = new LayoutCreator() {

			@Override
			public BatchResult<Layout> create(
				long userId, BatchSpec batchSpec, long groupId, String type,
				boolean privateLayout, boolean hidden,
				ProgressCallback progress) {

				return _support.capture(() -> assertEquals("portlet", type));
			}

		};

		_support.serve(
			new LayoutResourceCommand(), "_layoutCreator", creator, _data());
	}

	@Test
	void mbReplyDefaultsBodyFormatAndLocale() throws Exception {
		MBReplyCreator creator = new MBReplyCreator() {

			@Override
			public BatchResult<MBMessage> create(
				long userId, MBReplyBatchSpec spec, ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertEquals("This is a test reply.", spec.body()),
						() -> assertEquals("html", spec.format()),
						() -> assertEquals("en_US", spec.locale())));
			}

		};

		_support.serve(
			new MBReplyResourceCommand(), "_mbReplyCreator", creator,
			_data().put("threadId", "1"));
	}

	@Test
	void mbThreadDefaultsBodyAndFormat() throws Exception {
		MBThreadCreator creator = new MBThreadCreator() {

			@Override
			public BatchResult<MBMessage> create(
				long userId, MBThreadBatchSpec spec,
				ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertEquals(
							"This is a test message.", spec.body()),
						() -> assertEquals("html", spec.format())));
			}

		};

		_support.serve(
			new MBThreadResourceCommand(), "_mbThreadCreator", creator,
			_data().put("categoryId", "1"));
	}

	@Test
	void roleDefaultsToRegularWithEmptyDescription() throws Exception {
		RoleCreator creator = new RoleCreator() {

			@Override
			public BatchResult<Role> create(
				long userId, BatchSpec batchSpec, RoleType roleType,
				String description, ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertEquals(RoleType.REGULAR, roleType),
						() -> assertEquals("", description)));
			}

		};

		_support.serve(
			new RoleResourceCommand(), "_roleCreator", creator, _data());
	}

	@Test
	void siteDefaultsToOpenManualMembershipAndActive() throws Exception {
		SiteCreateUseCase useCase = new SiteCreateUseCase() {

			@Override
			public BatchResult<SiteItemResult> create(
				long userId, long companyId, BatchSpec batchSpec,
				SiteMembershipType membershipType, long parentGroupId,
				long siteTemplateId, boolean manualMembership,
				boolean inheritContent, boolean active, String description,
				long publicLayoutSetPrototypeId,
				long privateLayoutSetPrototypeId, ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertEquals(
							SiteMembershipType.OPEN, membershipType),
						() -> assertTrue(manualMembership, "manualMembership"),
						() -> assertTrue(active, "active")));
			}

		};

		_support.serve(
			new SiteResourceCommand(), "_siteCreateUseCase", useCase, _data());
	}

	@Test
	void wcmDefaultsToNeverExpireAndNeverReview() throws Exception {
		WebContentCreator creator = new WebContentCreator() {

			@Override
			public BatchResult<WebContentPerSiteResult> create(
				long userId, WebContentBatchSpec spec,
				ProgressCallback progress) {

				return _support.capture(
					() -> assertAll(
						() -> assertTrue(spec.neverExpire(), "neverExpire"),
						() -> assertTrue(spec.neverReview(), "neverReview")));
			}

		};

		_support.serve(
			new WcmResourceCommand(), "_webContentCreator", creator,
			_data().put("locales", "en_US"));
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

		if (input != null) {
			data.put("trackbackURLs", input);
		}

		_support.serve(command, "_blogsCreator", creator, data);
	}

	private JSONObject _data() {
		JSONObject data = ResourceCommandTestSupport.json();

		data.put("baseName", "test");
		data.put("count", "1");
		data.put("groupId", "1");

		return data;
	}

	private final ResourceCommandTestSupport _support =
		new ResourceCommandTestSupport();

}
