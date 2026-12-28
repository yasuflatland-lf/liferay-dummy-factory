package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.dynamic.data.mapping.model.DDMTemplate;
import com.liferay.dynamic.data.mapping.service.DDMStructureLocalService;
import com.liferay.dynamic.data.mapping.service.DDMTemplateLocalService;
import com.liferay.journal.model.JournalArticle;
import com.liferay.message.boards.model.MBThread;
import com.liferay.message.boards.service.MBThreadLocalService;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.transaction.TransactionInvoker;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.portal.kernel.util.LocaleThreadLocal;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.PortalUtil;
import com.liferay.support.tools.utils.JournalUtils;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CreatorDisplayNameWiringTest {

	@BeforeEach
	void setUp() throws Exception {
		Field field = TransactionInvokerUtil.class.getDeclaredField(
			"_transactionInvoker");

		field.setAccessible(true);
		_previousInvoker = (TransactionInvoker)field.get(null);
		_previousPortal = PortalUtil.getPortal();
		_locale = LocaleThreadLocal.setDefaultLocaleWithSafeCloseable(
			Locale.US);

		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker());
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(_previousInvoker);
		new PortalUtil().setPortal(_previousPortal);
		_locale.close();
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void site(int count) throws Throwable {
		SiteCreator creator = new SiteCreator();

		_capture(creator, "_groupLocalService", "addGroup", 6);

		_assertNames(
			count, creator.create(
				30L, 10L, new BatchSpec(count, "Base"), SiteMembershipType.OPEN,
				0L, 0L, false, false, true, "", 0L, 0L, _progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void role(int count) throws Throwable {
		RoleCreator creator = new RoleCreator();

		_capture(creator, "_roleLocalService", "addRole", 4);

		_assertNames(
			count, creator.create(
				30L, new BatchSpec(count, "Base"), RoleType.REGULAR, "",
				_progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void organization(int count) throws Throwable {
		OrganizationCreator creator = new OrganizationCreator();

		_capture(creator, "_organizationLocalService", "addOrganization", 2);

		_assertNames(
			count, creator.create(
				30L, new BatchSpec(count, "Base"), 0L, false, _progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void layout(int count) throws Throwable {
		LayoutCreator creator = new LayoutCreator();

		_inject(creator, "_companyScopedIds", new AcceptingIds());
		_capture(creator, "_layoutLocalService", "addLayout", 5);

		_assertNames(
			count, creator.create(
				30L, new BatchSpec(count, "Base"), 20L, "portlet",
				false, false, _progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void vocabulary(int count) throws Throwable {
		VocabularyCreator creator = new VocabularyCreator();

		_inject(creator, "_companyScopedIds", new AcceptingIds());
		_capture(creator, "_assetVocabularyLocalService", "addVocabulary", 2);

		_assertNames(
			count, creator.create(
				30L, 20L, new BatchSpec(count, "Base"), _progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void category(int count) throws Throwable {
		CategoryCreator creator = new CategoryCreator();

		_inject(creator, "_companyScopedIds", new AcceptingIds());
		_capture(creator, "_assetCategoryLocalService", "addCategory", 4);

		_assertNames(
			count, creator.create(
				30L, 20L, 40L, new BatchSpec(count, "Base"), _progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void mbCategory(int count) throws Throwable {
		MBCategoryCreator creator = new MBCategoryCreator();

		_inject(creator, "_companyScopedIds", new AcceptingIds());
		_capture(creator, "_mbCategoryLocalService", "addCategory", 3);

		_assertNames(
			count, creator.create(
				30L, 20L, new BatchSpec(count, "Base"), "", _progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void mbThread(int count) throws Throwable {
		MBThreadCreator creator = new MBThreadCreator();

		_inject(creator, "_companyScopedIds", new AcceptingIds());
		_injectUser(creator);
		_capture(creator, "_mbMessageLocalService", "addMessage", 7);

		MBThreadBatchSpec spec = new MBThreadBatchSpec(
			new BatchSpec(count, "Base"), 20L, 0L, "body", "html", null);

		_assertNames(count, creator.create(30L, spec, _progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void mbReply(int count) throws Throwable {
		MBReplyCreator creator = new MBReplyCreator();

		_inject(creator, "_companyScopedIds", new AcceptingIds());
		_injectUser(creator);
		_inject(
			creator, "_mbThreadLocalService",
			TestModelProxyUtil.proxy(
				MBThreadLocalService.class,
				Map.of("getMBThread", TestModelProxyUtil.proxy(
					MBThread.class, Map.of("getGroupId", 20L)))));
		_capture(creator, "_mbMessageLocalService", "addMessage", 7);

		MBReplyBatchSpec spec = new MBReplyBatchSpec(
			new BatchSpec(count, "Base"), 40L, "body", "html", false,
			"en_US", null);

		_assertNames(count, "RE: ", creator.create(30L, spec, _progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void blogs(int count) throws Throwable {
		BlogsCreator creator = new BlogsCreator();

		_inject(creator, "_companyScopedIds", new AcceptingIds());
		_capture(creator, "_blogsEntryLocalService", "addEntry", 1);

		BlogsBatchSpec spec = new BlogsBatchSpec(
			new BatchSpec(count, "Base"), 20L, "body", "", "", false,
			false, new String[0]);

		_assertNames(count, creator.create(30L, spec, _progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void document(int count) throws Throwable {
		DocumentCreator creator = new DocumentCreator();

		_inject(creator, "_companyScopedIds", new AcceptingIds());
		_capture(creator, "_dlAppLocalService", "addFileEntry", 6);

		DocumentBatchSpec spec = new DocumentBatchSpec(
			new BatchSpec(count, "Base"), 20L, 0L, "", null, null);

		_assertNames(count, creator.create(30L, spec, _progress));
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void simpleWebContent(int count) throws Throwable {
		_assertWebContent(count, 0, 0L, 0L);
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void structuredWebContent(int count) throws Throwable {
		_assertWebContent(count, 2, 40L, 50L);
	}

	private void _assertNames(int count, BatchResult<?> result) {
		_assertNames(count, "", result);
	}

	private void _assertNames(
		int count, String prefix, BatchResult<?> result) {

		assertTrue(result.success(), result.error());
		assertEquals(count, result.count());
		assertEquals(
			List.of(prefix + "Base 1", prefix + "Base 2").subList(0, count),
			_names);
	}

	private void _assertWebContent(
			int count, int type, long structureId, long templateId)
		throws Throwable {

		WebContentCreator creator = new WebContentCreator();
		Portal portal = TestModelProxyUtil.proxy(
			Portal.class, Map.of("getSiteDefaultLocale", Locale.US));
		DDMStructure structure = TestModelProxyUtil.proxy(
			DDMStructure.class, Map.of("getStructureId", 40L));
		DDMTemplate template = TestModelProxyUtil.proxy(
			DDMTemplate.class, Map.of("getTemplateKey", "template"));
		Group group = TestModelProxyUtil.proxy(
			Group.class, Map.of("getDescriptiveName", "Site"));

		new PortalUtil().setPortal(portal);
		_inject(creator, "_portal", portal);
		_inject(creator, "_companyScopedIds", new AcceptingIds());
		_injectUser(creator);
		_inject(
			creator, "_groupLocalService",
			TestModelProxyUtil.proxy(
				GroupLocalService.class, Map.of("fetchGroup", group)));
		_inject(
			creator, "_ddmStructureLocalService",
			TestModelProxyUtil.proxy(
				DDMStructureLocalService.class,
				Map.of(
					type == 0 ? "fetchStructure" : "getStructure", structure)));
		_inject(
			creator, "_ddmTemplateLocalService",
			TestModelProxyUtil.proxy(
				DDMTemplateLocalService.class,
				Map.of("getTemplate", template)));
		_inject(creator, "_journalUtils", new StubJournalUtils());
		_capture(creator, "_journalArticleLocalService", "addArticle", 4);

		WebContentBatchSpec spec = new WebContentBatchSpec(
			new BatchSpec(count, "Base"), new long[] {20L}, 0L,
			new String[0], true, true, type, "body", 0, 0, 0, "",
			structureId, templateId, null);

		_assertNames(count, creator.create(30L, spec, _progress));
	}

	private void _capture(
			Object creator, String fieldName, String methodName, int index)
		throws Exception {

		Field field = creator.getClass().getDeclaredField(fieldName);
		Class<?> type = field.getType();

		_inject(
			creator, fieldName,
			Proxy.newProxyInstance(
				type.getClassLoader(), new Class<?>[] {type},
				(proxy, method, args) -> {
					if (methodName.equals("addArticle") &&
						method.getName().equals("updateArticle")) {

						return TestModelProxyUtil.proxy(
							JournalArticle.class, Map.of());
					}

					assertEquals(methodName, method.getName());

					Object name = args[index];

					if (name instanceof Map<?, ?> localized) {
						name = localized.get(Locale.US);
					}

					_names.add((String)name);

					return TestModelProxyUtil.proxy(
						method.getReturnType(), Map.of());
				}));
	}

	private void _inject(Object creator, String name, Object value)
		throws Exception {

		Field field = creator.getClass().getDeclaredField(name);

		field.setAccessible(true);
		field.set(creator, value);
	}

	private void _injectUser(Object creator) throws Exception {
		User user = TestModelProxyUtil.proxy(
			User.class, Map.of("getFullName", "User", "getCompanyId", 10L));

		_inject(
			creator, "_userLocalService",
			TestModelProxyUtil.proxy(
				UserLocalService.class, Map.of("getUser", user)));
	}

	private SafeCloseable _locale;
	private final List<String> _names = new ArrayList<>();
	private TransactionInvoker _previousInvoker;
	private Portal _previousPortal;
	private final ProgressCallback _progress = (current, total) -> {};

	private static class AcceptingIds extends CompanyScopedIds {

		@Override
		public long companyId(long userId) {
			return 10L;
		}

		@Override
		public void ddmStructure(long companyId, String parameter, long id) {
		}

		@Override
		public void ddmTemplate(long companyId, String parameter, long id) {
		}

		@Override
		public void group(long companyId, String parameter, long id) {
		}

		@Override
		public void thread(long companyId, String parameter, long id) {
		}

		@Override
		public void vocabulary(long companyId, String parameter, long id) {
		}

	}

	private static class StubJournalUtils extends JournalUtils {

		@Override
		public String buildFields(
			long groupId, DDMStructure structure, String[] locales) {

			return "<root/>";
		}

		@Override
		public String buildFields(
			long groupId, String[] locales, String baseArticle) {

			return "<root/>";
		}

	}

}
