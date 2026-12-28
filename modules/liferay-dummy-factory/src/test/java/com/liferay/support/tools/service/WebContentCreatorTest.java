package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.AcceptingIds;
import static com.liferay.support.tools.service.CreatorTestSupport.inject;
import static com.liferay.support.tools.service.CreatorTestSupport.injectProxy;
import static com.liferay.support.tools.service.CreatorTestSupport.recordTransactions;
import static com.liferay.support.tools.workflow.adapter.TestModelProxyUtil.proxy;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.dynamic.data.mapping.model.DDMForm;
import com.liferay.dynamic.data.mapping.model.DDMFormField;
import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.dynamic.data.mapping.model.DDMTemplate;
import com.liferay.journal.model.JournalArticle;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.language.LanguageUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvoker;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.portal.kernel.util.LocaleThreadLocal;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.PortalUtil;
import com.liferay.support.tools.constants.LDFPortletKeys;
import com.liferay.support.tools.utils.JournalUtils;
import com.liferay.support.tools.utils.RandomizeContentGenerator;

import java.io.Serializable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;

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
		Field field = TransactionInvokerUtil.class.getDeclaredField(
			"_transactionInvoker");

		field.setAccessible(true);
		_previousInvoker = (TransactionInvoker)field.get(null);
		_previousLanguage = LanguageUtil.getLanguage();
		new LanguageUtil().setLanguage(
			proxy(
				Language.class, Map.of("isAvailableLocale", true)));
		_previousPortal = PortalUtil.getPortal();
		_previousLocale = Locale.getDefault();
		Locale.setDefault(Locale.US);
		_locale = LocaleThreadLocal.setDefaultLocaleWithSafeCloseable(
			Locale.US);
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker());
		new PortalUtil().setPortal(
			proxy(Portal.class, Map.of("getClassNameId", 1L)));

		inject(_creator, "_companyScopedIds", new AcceptingIds());
		injectProxy(
			_creator, "_language",
			(language, method, args) -> {
				assertEquals("isAvailableLocale", method.getName());
				assertEquals(2, args.length);

				var check = Map.entry((Long)args[0], (String)args[1]);

				_localeChecks.add(check);

				return !_unavailableLocales.contains(check);
			});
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
			(service, method, args) -> {
				if (method.getName().equals("fetchStructure") &&
					args[0].equals(_missingStructureGroup)) {

					return null;
				}

				return proxy(DDMStructure.class, Map.of("getStructureId", 40L));
			});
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
				_articleArguments.add(
					List.of(
						Map.copyOf((Map<?, ?>)args[4]),
						Map.copyOf((Map<?, ?>)args[5]),
						args[6], args[7], args[8]));

				if ((_failure != null) && (_groups.size() == 2)) {
					throw _failure;
				}

				return _article;
			});
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(_previousInvoker);
		new LanguageUtil().setLanguage(_previousLanguage);
		new PortalUtil().setPortal(_previousPortal);
		_locale.close();
		Locale.setDefault(_previousLocale);
	}

	@Test
	void usesOwnFormOrderForUpgradedChildStructure() throws Throwable {
		DDMFormField heading = new DDMFormField("Heading", "text");

		heading.setDataType("string");
		heading.setRequired(true);

		DDMFormField fieldset = new DDMFormField(
			"parentStructureFieldSet", "fieldset");

		fieldset.addNestedDDMFormField(heading);

		DDMForm form = new DDMForm();
		DDMForm hierarchy = new DDMForm();

		form.addDDMFormField(fieldset);
		hierarchy.addDDMFormField(heading);
		hierarchy.addDDMFormField(fieldset);
		hierarchy.addDDMFormField(_requiredImage());
		_useStructure(form, hierarchy);

		BatchResult<WebContentPerSiteResult> result = _create(
			2, 1, new String[0], 20L);

		assertTrue(result.success(), result.error());
		assertEquals(
			List.of("parentStructureFieldSet", "Heading"),
			List.copyOf(_fieldValues.keySet()));
		assertEquals(
			Map.of(Locale.US, _fieldValues.get("Heading")),
			_articleArguments.get(0).get(0));
	}

	@Test
	void rejectsRequiredImageBeforeEitherSiteStarts() throws Exception {
		_requireImage();

		List<String> transactions = new ArrayList<>();

		CreatorTestSupport.recordTransactions(transactions);

		IllegalArgumentException error = assertThrows(
			IllegalArgumentException.class,
			() -> _create(2, 2, new String[0], 20L, 21L));

		assertEquals(
			"ddmStructureId 40 has a required field 'Photo' of type 'image' " +
				"that cannot be generated",
			error.getMessage());
		assertTrue(_localeLookups.isEmpty());
		assertTrue(transactions.isEmpty());
		assertTrue(_groups.isEmpty());
		assertTrue(_progress.isEmpty());
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1})
	void ignoresRequiredImageOutsideStructureMode(int type) throws Throwable {
		_requireImage();

		BatchResult<WebContentPerSiteResult> result = _create(
			type, 1, 40L, 0L, new String[0], 20L, 21L);

		assertTrue(result.success(), result.error());
		assertEquals(List.of(20L, 21L), _groups);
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
		assertTrue(_localeChecks.isEmpty());
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2})
	void rejectsUnknownLocaleBeforeCreatingArticles(int type) {
		_unavailableLocales.add(Map.entry(20L, "zz_ZZ"));

		_assertLocaleRejected(
			type, new String[] {"zz_ZZ"},
			"locales entry 'zz_ZZ' is not available in groupId 20", 20L);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2})
	void rejectsLocaleUnavailableAtSecondSite(int type) {
		_unavailableLocales.add(Map.entry(21L, "fr_FR"));

		_assertLocaleRejected(
			type, new String[] {"fr_FR"},
			"locales entry 'fr_FR' is not available in groupId 21", 20L, 21L);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2})
	void rejectsUnavailableSecondLocaleBeforeCreatingArticles(int type) {
		_unavailableLocales.add(Map.entry(21L, "fr_FR"));

		_assertLocaleRejected(
			type, new String[] {"en_US", "fr_FR"},
			"locales entry 'fr_FR' is not available in groupId 21", 20L, 21L);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2})
	void checksEveryExplicitLocaleOnBothSites(int type) throws Throwable {
		BatchResult<WebContentPerSiteResult> result = _create(
			type, 1, new String[] {"fr_FR", "en_US"}, 20L, 21L);

		assertTrue(result.success(), result.error());
		assertEquals(List.of(20L, 21L), _groups);
		assertEquals(
			Set.of(
				Map.entry(20L, "fr_FR"), Map.entry(20L, "en_US"),
				Map.entry(21L, "fr_FR"), Map.entry(21L, "en_US")),
			_localeChecks);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2})
	void keepsSiteLocaleWhenCompanyRejectsIt(int type) throws Throwable {
		new LanguageUtil().setLanguage(
			proxy(Language.class, Map.of("isAvailableLocale", false)));

		_assertLocales(
			type, new String[] {"fr_FR"}, Locale.FRANCE, Locale.FRANCE);
		assertEquals(
			Set.of(Map.entry(20L, "fr_FR"), Map.entry(21L, "fr_FR")),
			_localeChecks);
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

	@ParameterizedTest
	@CsvSource({
		"0, Foo 1, Foo 2, " + LDFPortletKeys.DDM_STRUCTURE_KEY,
		"1, title 1, title 2, " + LDFPortletKeys.DDM_STRUCTURE_KEY,
		"2, Foo 1, Foo 2, template"
	})
	void passesArticleArguments(
			int type, String first, String second, String templateKey)
		throws Throwable {

		BatchResult<WebContentPerSiteResult> result = _create(
			type, 2, new String[0], 20L);

		assertTrue(result.success(), result.error());
		Map<Locale, String> description = Map.of(Locale.US, "Foo");

		assertEquals(
			List.of(
				List.of(
					Map.of(Locale.US, first), description, "xml", 40L,
					templateKey),
				List.of(
					Map.of(Locale.US, second), description, "xml", 40L,
					templateKey)),
			_articleArguments);
	}

	@Test
	void omitsNumberForSingleDummyTitle() throws Throwable {
		BatchResult<WebContentPerSiteResult> result = _create(
			1, 1, new String[0], 20L);

		assertTrue(result.success(), result.error());
		assertEquals(1, _articleArguments.size());
		assertEquals(
			Map.of(Locale.US, "title"), _articleArguments.get(0).get(0));
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1})
	void continuesAfterMissingBasicStructure(int type) throws Throwable {
		_missingStructureGroup = 21L;

		BatchResult<WebContentPerSiteResult> result = _create(
			type, 2, new String[0], 21L, 22L);

		assertEquals(
			List.of(
				new WebContentPerSiteResult(
					21L, "Site 21", 0, 2,
					"Basic Web Content structure '" +
						LDFPortletKeys.DDM_STRUCTURE_KEY +
							"' not found for group 21"),
				new WebContentPerSiteResult(22L, "Site 22", 2, 0, null)),
			result.items());
		assertEquals(List.of(22L, 22L), _groups);
	}

	@ParameterizedTest
	@CsvSource({
		"_ddmStructureLocalService, getStructure",
		"_ddmTemplateLocalService, getTemplate"
	})
	void reportsLookupFailureForEachSite(String serviceField, String lookup)
		throws Throwable {

		String message = lookup + " failed";

		injectProxy(
			_creator, serviceField,
			(service, method, args) -> {
				assertEquals(lookup, method.getName());

				throw new PortalException(message);
			});

		BatchResult<WebContentPerSiteResult> result = _create(
			2, 2, new String[0], 20L, 22L);

		assertEquals(
			List.of(
				new WebContentPerSiteResult(20L, "Site 20", 0, 2, message),
				new WebContentPerSiteResult(22L, "Site 22", 0, 2, message)),
			result.items());
		assertTrue(_groups.isEmpty());
	}

	@Test
	void continuesWithNextSiteWhenDummyTitleFails() throws Throwable {
		_titleFailure = new IllegalStateException("title failed");

		BatchResult<WebContentPerSiteResult> result = _create(
			1, 3, new String[0], 20L, 22L);

		assertEquals(
			List.of(
				new WebContentPerSiteResult(
					20L, "Site 20", 1, 2, "title failed"),
				new WebContentPerSiteResult(22L, "Site 22", 3, 0, null)),
			result.items());
		assertEquals(List.of(20L, 22L, 22L, 22L), _groups);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2})
	void buildsDraftInsideTransaction(int type) throws Throwable {
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker() {

				@Override
				public <T> T invoke(
						TransactionConfig config, Callable<T> callable)
					throws Throwable {

					_transactionActive = true;

					try {
						return callable.call();
					}
					finally {
						_transactionActive = false;
					}
				}

			});

		_assertLocales(type, new String[0], Locale.US, Locale.JAPAN);
		assertEquals(
			Collections.nCopies((type == 1) ? 6 : 2, true), _draftTransactions);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2})
	void reportsProgressAndKeepsCreatedCountWhenFieldsFail(int type)
		throws Throwable {

		_fieldFailure = new IllegalStateException("fields failed");

		BatchResult<WebContentPerSiteResult> result = _create(
			type, 3, new String[0], 20L);

		assertEquals(
			List.of(
				new WebContentPerSiteResult(
					20L, "Site 20", 1, 2, "fields failed")),
			result.items());
		assertEquals(List.of(20L), _groups);
		assertEquals(List.of(List.of(1L, 3L), List.of(2L, 3L)), _progress);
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

	private void _assertLocaleRejected(
		int type, String[] locales, String message, long... groups) {

		List<String> transactions = new ArrayList<>();

		recordTransactions(transactions);

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _create(type, 1, locales, groups));

		assertEquals(message, exception.getMessage());
		assertTrue(_groups.isEmpty());
		assertTrue(transactions.isEmpty());
		assertTrue(_localeLookups.isEmpty());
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
			new BatchSpec(count, "Foo"), groups, 0L, locales, true, true,
			WebContentMode.fromCode(type), "body", 2, 2, 0, "", structureId,
			templateId, null);

		return _creator.create(
			30L, spec,
			(current, total) -> _progress.add(List.of(current, total)));
	}

	private void _requireImage() throws ReflectiveOperationException {
		DDMForm form = new DDMForm();

		form.addDDMFormField(_requiredImage());
		_useStructure(form, form);
	}

	private DDMFormField _requiredImage() {
		DDMFormField photo = new DDMFormField("Photo", "image");

		photo.setDataType("image");
		photo.setRequired(true);

		return photo;
	}

	private void _useStructure(DDMForm form, DDMForm hierarchy)
		throws ReflectiveOperationException {

		inject(
			_creator, "_companyScopedIds",
			new AcceptingIds() {

				@Override
				public DDMStructure ddmStructure(
					long companyId, String parameter, long id) {

					assertEquals(40L, id);

					return proxy(
						DDMStructure.class,
						Map.of(
							"getStructureId", id, "getDDMForm", form,
							"getFullHierarchyDDMForm", hierarchy));
				}

			});
	}

	private final JournalArticle _article = proxy(
		JournalArticle.class, Map.of("getUserId", 30L));
	private final List<List<Object>> _articleArguments = new ArrayList<>();
	private final List<String> _contentLanguages = new ArrayList<>();
	private final WebContentCreator _creator = new WebContentCreator();
	private final List<Set<?>> _descriptions = new ArrayList<>();
	private final List<Boolean> _draftTransactions = new ArrayList<>();
	private PortalException _failure;
	private RuntimeException _fieldFailure;
	private final List<Long> _fieldGroups = new ArrayList<>();
	private final List<List<String>> _fieldLocales = new ArrayList<>();
	private Map<String, Serializable> _fieldValues;
	private final List<Long> _groups = new ArrayList<>();
	private SafeCloseable _locale;
	private final Set<Map.Entry<Long, String>> _localeChecks = new HashSet<>();
	private PortalException _localeFailure;
	private final List<Long> _localeLookups = new ArrayList<>();
	private Long _missingStructureGroup;
	private TransactionInvoker _previousInvoker;
	private Language _previousLanguage;
	private Locale _previousLocale;
	private Portal _previousPortal;
	private final List<List<Long>> _progress = new ArrayList<>();
	private RuntimeException _titleFailure;
	private final List<String> _titleLanguages = new ArrayList<>();
	private final List<Set<?>> _titles = new ArrayList<>();
	private boolean _transactionActive;
	private final Set<Map.Entry<Long, String>> _unavailableLocales =
		new HashSet<>();

	private class StubGenerator extends RandomizeContentGenerator {

		@Override
		public String generateRandomContents(
			String language, int paragraphs, int amount, String links) {

			_draftTransactions.add(_transactionActive);
			_contentLanguages.add(language);

			return "body";
		}

		@Override
		public String generateRandomTitleString(String language, int words) {
			_draftTransactions.add(_transactionActive);
			_titleLanguages.add(language);

			if ((_titleFailure != null) && (_titleLanguages.size() == 2)) {
				throw _titleFailure;
			}

			return "title";
		}

	}

	private class StubJournalUtils extends JournalUtils {

		@Override
		public String buildFields(long groupId, String[] locales, String body) {
			_draftTransactions.add(_transactionActive);
			_fieldGroups.add(groupId);
			_fieldLocales.add(List.of(locales));

			if ((_fieldFailure != null) && (_fieldGroups.size() == 2)) {
				throw _fieldFailure;
			}

			return "xml";
		}

		@Override
		public String buildFields(
			long groupId, DDMStructure structure, String[] locales,
			Map<String, Serializable> values) {

			_fieldValues = values;

			return buildFields(groupId, locales, "");
		}

	}

}
