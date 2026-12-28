package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.AcceptingIds;
import static com.liferay.support.tools.service.CreatorTestSupport.inject;
import static com.liferay.support.tools.service.CreatorTestSupport.injectProxy;
import static com.liferay.support.tools.workflow.adapter.TestModelProxyUtil.proxy;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.dynamic.data.mapping.model.DDMTemplate;
import com.liferay.journal.model.JournalArticle;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.language.LanguageUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.portal.kernel.util.LocaleThreadLocal;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.PortalUtil;
import com.liferay.support.tools.utils.JournalUtils;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.utils.RandomizeContentGenerator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class WebContentCreatorTest {

	@BeforeEach
	void setUp() throws ReflectiveOperationException {
		_previousLanguage = LanguageUtil.getLanguage();
		new LanguageUtil().setLanguage(
			proxy(
				Language.class, Map.of("isAvailableLocale", true)));
		_previousPortal = PortalUtil.getPortal();
		_locale = LocaleThreadLocal.setDefaultLocaleWithSafeCloseable(
			Locale.US);
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker());
		new PortalUtil().setPortal(
			proxy(Portal.class, Map.of("getClassNameId", 1L)));

		inject(_creator, "_companyScopedIds", new AcceptingIds());
		injectProxy(
			_creator, "_portal",
			(portal, method, args) -> {
				assertEquals("getSiteDefaultLocale", method.getName());

				_localeLookups.add((Long)args[0]);

				if (args[0].equals(20L) || args[0].equals(22L)) {
					return Locale.US;
				}

				assertEquals(21L, args[0]);

				if (_localeFailure != null) {
					throw _localeFailure;
				}

				return Locale.JAPAN;
			});
		injectProxy(
			_creator, "_groupLocalService",
			(service, method, args) -> proxy(
				Group.class, Map.of("getDescriptiveName", "Site " + args[0])));
		injectProxy(
			_creator, "_userLocalService",
			(service, method, args) -> proxy(
				User.class, Map.of("getCompanyId", 10L)));
		injectProxy(
			_creator, "_ddmStructureLocalService",
			(service, method, args) -> proxy(
				DDMStructure.class, Map.of("getStructureId", 40L)));
		injectProxy(
			_creator, "_ddmTemplateLocalService",
			(service, method, args) -> proxy(
				DDMTemplate.class, Map.of("getTemplateKey", "template")));
		inject(_creator, "_journalUtils", new StubJournalUtils());
		inject(_creator, "_randomizeContentGenerator", new StubGenerator());
		injectProxy(
			_creator, "_journalArticleLocalService",
			(service, method, args) -> {
				if (method.getName().equals("updateArticle")) {
					return _article;
				}

				assertEquals("addArticle", method.getName());
				_groups.add((Long)args[2]);
				_titles.add(((Map<?, ?>)args[4]).keySet());
				_descriptions.add(((Map<?, ?>)args[5]).keySet());

				if ((_failure != null) && (_groups.size() == 2)) {
					throw _failure;
				}

				return _article;
			});
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
		new LanguageUtil().setLanguage(_previousLanguage);
		new PortalUtil().setPortal(_previousPortal);
		_locale.close();
	}

	@Test
	void retainsCommittedCountOnBlankMessage() throws Throwable {
		_assertBlankMessage(new PortalException(" "));
	}

	@Test
	void retainsCommittedCountOnAnonymousBlankMessage() throws Throwable {
		_assertBlankMessage(
			new PortalException(" ") {
			});
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2})
	void usesEachSiteDefault(int type) throws Throwable {
		_assertLocales(type, new String[0], Locale.US, Locale.JAPAN);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2})
	void respectsExplicitLocaleOnBothSites(int type) throws Throwable {
		_assertLocales(
			type, new String[] {"fr_FR"}, Locale.FRANCE, Locale.FRANCE);
	}

	@ParameterizedTest
	@CsvSource({
		"-1, 0, 0, Unknown createContentsType: -1",
		"3, 0, 0, Unknown createContentsType: 3",
		"2, 0, 50, ddmStructureId must be a positive number",
		"2, 40, 0, ddmTemplateId must be a positive number"
	})
	void rejectsInvalidTypeOrIdsBeforeLocaleLookup(
		int type, long structureId, long templateId, String message) {

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _create(
				type, 1, structureId, templateId, new String[0], 20L));

		assertEquals(message, exception.getMessage());
		assertTrue(_localeLookups.isEmpty());
		assertTrue(_groups.isEmpty());
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2})
	void continuesWithOtherSitesWhenLocaleLookupFails(int type)
		throws Throwable {

		_localeFailure = new PortalException("locale unavailable");

		BatchResult<WebContentPerSiteResult> result;

		try (CapturedLog log = new CapturedLog(
				WebContentCreator.class, Level.ERROR)) {

			result = _create(type, 2, new String[0], 20L, 21L, 22L);

			assertEquals(1, log.events().size());

			LogEvent event = log.events().get(0);

			assertEquals(Level.ERROR, event.getLevel());
			assertEquals(
				"Failed to resolve the default locale of group 21",
				event.getMessage().getFormattedMessage());
			assertSame(_localeFailure, event.getThrown());
			assertEquals("locale unavailable", event.getThrown().getMessage());
		}

		assertFalse(result.success());
		assertEquals(6, result.requested());
		assertEquals(4, result.count());
		assertEquals(2, result.skipped());
		assertEquals(
			List.of(
				new WebContentPerSiteResult(20L, "Site 20", 2, 0, null),
				new WebContentPerSiteResult(
					21L, "Site 21", 0, 2, "locale unavailable"),
				new WebContentPerSiteResult(22L, "Site 22", 2, 0, null)),
			result.items());
		assertEquals(List.of(20L, 20L, 22L, 22L), _groups);
	}

	private void _assertBlankMessage(PortalException failure) throws Throwable {
		_failure = failure;

		BatchResult<WebContentPerSiteResult> result = _create(
			0, 3, new String[] {"en_US"}, 20L);

		assertFalse(result.success());
		assertEquals(3, result.requested());
		assertEquals(1, result.count());
		assertEquals(2, result.skipped());
		assertEquals(
			List.of(
				new WebContentPerSiteResult(
					20L, "Site 20", 1, 2, failure.getClass().getName())),
			result.items());
		assertEquals(List.of(20L, 20L), _groups);
	}

	private void _assertLocales(
			int type, String[] locales, Locale first, Locale second)
		throws Throwable {

		BatchResult<WebContentPerSiteResult> result = _create(
			type, 1, locales, 20L, 21L);

		assertTrue(result.success(), result.error());
		assertEquals(List.of(20L, 21L), _groups);
		List<Set<Locale>> keys = List.of(Set.of(first), Set.of(second));
		List<String> languages = (type == 1) ?
			List.of(first.getLanguage(), second.getLanguage()) : List.of();

		assertAll(
			() -> assertEquals(keys, _titles, "title locales"),
			() -> assertEquals(keys, _descriptions, "description locales"),
			() -> assertEquals(List.of(20L, 21L), _fieldGroups),
			() -> assertEquals(
				List.of(List.of(first.toString()), List.of(second.toString())),
				_fieldLocales, "buildFields locales"),
			() -> assertEquals(languages, _titleLanguages, "title languages"),
			() -> assertEquals(languages, _contentLanguages, "body languages"));
	}

	private BatchResult<WebContentPerSiteResult> _create(
			int type, int count, String[] locales, long... groups)
		throws Throwable {

		return _create(
			type, count, (type == 2) ? 40L : 0L, (type == 2) ? 50L : 0L,
			locales, groups);
	}

	private BatchResult<WebContentPerSiteResult> _create(
			int type, int count, long structureId, long templateId,
			String[] locales, long... groups)
		throws Throwable {

		WebContentBatchSpec spec = new WebContentBatchSpec(
			new BatchSpec(count, "Foo"), groups, 0L, locales, true, true, type,
			"body", 2, 2, 0, "", structureId, templateId, null);

		return _creator.create(30L, spec, ProgressCallback.NOOP);
	}

	private final JournalArticle _article = proxy(
		JournalArticle.class, Map.of("getUserId", 30L));
	private final List<String> _contentLanguages = new ArrayList<>();
	private final WebContentCreator _creator = new WebContentCreator();
	private final List<Set<?>> _descriptions = new ArrayList<>();
	private PortalException _failure;
	private final List<Long> _fieldGroups = new ArrayList<>();
	private final List<List<String>> _fieldLocales = new ArrayList<>();
	private final List<Long> _groups = new ArrayList<>();
	private SafeCloseable _locale;
	private PortalException _localeFailure;
	private final List<Long> _localeLookups = new ArrayList<>();
	private Language _previousLanguage;
	private Portal _previousPortal;
	private final List<String> _titleLanguages = new ArrayList<>();
	private final List<Set<?>> _titles = new ArrayList<>();

	private class StubGenerator extends RandomizeContentGenerator {

		@Override
		public String generateRandomContents(
			String language, int paragraphs, int amount, String links) {

			_contentLanguages.add(language);

			return "body";
		}

		@Override
		public String generateRandomTitleString(String language, int words) {
			_titleLanguages.add(language);

			return "title";
		}

	}

	private class StubJournalUtils extends JournalUtils {

		@Override
		public String buildFields(long groupId, String[] locales, String body) {
			_fieldGroups.add(groupId);
			_fieldLocales.add(List.of(locales));

			return "xml";
		}

		@Override
		public String buildFields(
			long groupId, DDMStructure structure, String[] locales) {

			return buildFields(groupId, locales, "");
		}

	}

}
