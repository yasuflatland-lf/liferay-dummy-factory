package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.AcceptingIds;
import static com.liferay.support.tools.service.CreatorTestSupport.inject;
import static com.liferay.support.tools.service.CreatorTestSupport.injectProxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.document.library.kernel.model.DLFolder;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Repository;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.module.service.Snapshot;
import com.liferay.portal.kernel.repository.LocalRepository;
import com.liferay.portal.kernel.repository.RepositoryProvider;
import com.liferay.portal.kernel.repository.RepositoryProviderUtil;
import com.liferay.portal.kernel.repository.capabilities.TemporaryFileEntriesCapability;
import com.liferay.portal.kernel.repository.capabilities.TemporaryFileEntriesScope;
import com.liferay.portal.kernel.repository.model.FileEntry;
import com.liferay.portal.kernel.repository.model.Folder;
import com.liferay.portal.kernel.service.RepositoryLocalService;
import com.liferay.portal.kernel.service.RepositoryLocalServiceUtil;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.transaction.TransactionInvoker;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.constants.LDFPortletKeys;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.io.InputStream;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;

import org.junit.jupiter.api.Test;

class DocumentCreatorTest {

	@Test
	void rejectsFolderFromAnotherSiteBeforeLoadingUploads() throws Throwable {
		CompanyScopedIds ids = _companyScopedIds(21L);

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _create(ids, 40L, 1, "template.pdf"));

		assertEquals(
			"folderId 40 does not belong to groupId 20", exception.getMessage());
		assertTrue(_calls.isEmpty());
		assertTrue(_loaded.isEmpty());
	}

	@Test
	void createsDocumentInFolderOfSameSite() throws Throwable {
		assertTrue(
			_create(_companyScopedIds(20L), 40L, 1, "template.pdf").success());
		assertEquals(1, _calls.size());
		assertEquals(40L, _calls.get(0)[3]);
		_assertServiceContext();
	}

	@Test
	void createsDocumentInRootWithoutFolderLookup() throws Throwable {
		assertTrue(_create(_companyScopedIds(null), 0L, 1).success());
		assertEquals(1, _calls.size());
		assertEquals(0L, _calls.get(0)[3]);
	}

	@Test
	void generatedTextUsesCallerCompanyAndSiteInServiceContext()
		throws Throwable {

		assertTrue(_create(1).success());
		_assertServiceContext();
	}

	@Test
	void uploadedTemplateUsesCallerCompanyAndSiteInServiceContext()
		throws Throwable {

		assertTrue(_create(1, "template.pdf").success());
		_assertServiceContext();
	}

	@Test
	void uploadedFileUsesDisplayTitleWithoutExtension() throws Throwable {
		assertTrue(_create(1, "template.pdf").success());

		Object[] args = _calls.get(0);

		assertEquals("Report 1.pdf", args[4]);
		assertEquals("application/pdf", args[5]);
		assertEquals("Report 1", args[6]);
		assertSame(_stream, args[10]);
		assertEquals(12345L, args[11]);
	}

	@Test
	void missingUploadPreservesOtherUploadsAndRejectsBatch() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _create(2, "template.pdf", "missing.pdf"));

		assertTrue(exception.getMessage().contains("missing.pdf"));
		assertSame(_missing, exception.getCause());
		assertTrue(_calls.isEmpty());
		assertTrue(_deleted.isEmpty());
	}

	@Test
	void missingUploadLogsFileNameAndCauseAtWarn() {
		try (CapturedLog log = new CapturedLog(
				DocumentCreator.class, Level.WARN)) {

			assertThrows(
				IllegalArgumentException.class, () -> _create(1, "missing.pdf"));

			List<LogEvent> events = log.events();

			assertEquals(1, events.size());

			LogEvent event = events.get(0);

			assertEquals(Level.WARN, event.getLevel());
			assertTrue(
				event.getMessage().getFormattedMessage().contains("missing.pdf"));
			assertSame(_missing, event.getThrown());
		}
	}

	@Test
	void blankNamesAreIgnoredAmongUploads() throws Throwable {
		assertTrue(_create(1, "", "template.pdf", " ").success());
		assertEquals(List.of("template.pdf"), _loaded);
		assertEquals("Report 1.pdf", _calls.get(0)[4]);
	}

	@Test
	void onlyBlankNamesGenerateTextPlaceholders() throws Throwable {
		assertTrue(_create(2, "", " ").success());
		assertTrue(_loaded.isEmpty());
		assertEquals(2, _calls.size());

		for (int i = 0; i < 2; i++) {
			Object[] args = _calls.get(i);

			assertEquals("Report " + (i + 1) + ".txt", args[4]);
			assertEquals("text/plain", args[5]);
			assertInstanceOf(byte[].class, args[10]);
		}
	}

	@Test
	void portalExceptionSkipsDocumentAndReportsCause() throws Throwable {
		_failure = new PortalException("quota exceeded");

		BatchResult<FileEntry> result = _create(3);

		assertFalse(result.success());
		assertEquals(3, result.requested());
		assertEquals(2, result.count());
		assertEquals(1, result.skipped());
		assertEquals(List.of("1/3", "2/3", "3/3"), _progress);
		assertEquals(
			"Created 2 of 3 documents; 1 skipped " +
				"(last: 'Report 2' PortalException: quota exceeded).",
			result.error());
	}

	@Test
	void runtimeFailureKeepsFirstDocumentAndDeletesUploads() throws Throwable {
		_failure = new RuntimeException("storage unavailable");

		BatchResult<FileEntry> result = _create(3, "a.pdf", "b.pdf");

		assertFalse(result.success());
		assertEquals(3, result.requested());
		assertEquals(1, result.count());
		assertEquals(List.of(_first), result.items());
		assertEquals(0, result.skipped());
		assertTrue(result.error().contains(_failure.getMessage()));
		assertEquals(2, _calls.size());
		_assertDeletedOnce();
	}

	@Test
	void errorOnSecondDocumentDeletesUploadsAndRethrows() {
		_failure = new Error("storage failed");

		assertSame(
			_failure,
			assertThrows(Error.class, () -> _create(3, "a.pdf", "b.pdf")));
		assertEquals(2, _calls.size());
		_assertDeletedOnce();
	}

	@Test
	void successfulBatchDeletesUploads() throws Throwable {
		assertTrue(_create(3, "a.pdf", "b.pdf").success());
		_assertDeletedOnce();
	}

	private void _assertDeletedOnce() {
		assertEquals(
			List.of("a.pdf", "b.pdf"), _deleted.stream().sorted().toList());
	}

	private void _assertServiceContext() {
		assertEquals(1, _calls.size());

		Object[] args = _calls.get(0);
		ServiceContext serviceContext = (ServiceContext)args[args.length - 1];

		assertEquals(10L, serviceContext.getCompanyId());
		assertEquals(20L, serviceContext.getScopeGroupId());
	}

	private CompanyScopedIds _companyScopedIds(Long folderGroupId)
		throws ReflectiveOperationException {

		CompanyScopedIds ids = new CompanyScopedIds();

		injectProxy(
			ids, "_userLocalService",
			(proxy, method, args) -> {
				assertEquals("fetchUser", method.getName());
				assertEquals(30L, args[0]);

				return TestModelProxyUtil.proxy(
					User.class, Map.of("getCompanyId", 10L));
			});
		injectProxy(
			ids, "_groupLocalService",
			(proxy, method, args) -> {
				assertEquals("fetchGroup", method.getName());
				assertEquals(20L, args[0]);

				return TestModelProxyUtil.proxy(
					Group.class, Map.of("getCompanyId", 10L));
			});
		injectProxy(
			ids, "_dlFolderLocalService",
			(proxy, method, args) -> {
				assertNotNull(
					folderGroupId, "Root must not trigger a folder lookup");
				assertEquals("fetchDLFolder", method.getName());
				assertEquals(40L, args[0]);

				return TestModelProxyUtil.proxy(
					DLFolder.class,
					Map.of("getCompanyId", 10L, "getGroupId", folderGroupId));
			});

		return ids;
	}

	private BatchResult<FileEntry> _create(int count, String... names)
		throws Throwable {

		return _create(new AcceptingIds(), 0L, count, names);
	}

	private BatchResult<FileEntry> _create(
			CompanyScopedIds ids, long folderId, int count, String... names)
		throws Throwable {

		DocumentCreator creator = new DocumentCreator();

		inject(creator, "_companyScopedIds", ids);
		injectProxy(
			creator, "_dlAppLocalService",
			(proxy, method, args) -> {
				assertEquals("addFileEntry", method.getName());

				_calls.add(args);

				if ((_calls.size() == 2) && (_failure != null)) {
					throw _failure;
				}

				return (_calls.size() == 1) ? _first :
					TestModelProxyUtil.proxy(FileEntry.class, Map.of());
			});

		TransactionInvoker invoker = (TransactionInvoker)_field(
			TransactionInvokerUtil.class, "_transactionInvoker").get(null);
		RepositoryLocalService service =
			RepositoryLocalServiceUtil.getService();

		// Supply the provider directly because Snapshot normally queries OSGi.
		Object snapshot = _field(
			RepositoryProviderUtil.class, "_repositoryProviderSnapshot").get(
				null);
		Field supplier = _field(Snapshot.class, "_serviceSupplier");
		Object previous = supplier.get(snapshot);

		try {
			RepositoryProvider provider = _provider();

			supplier.set(
				snapshot, (Supplier<RepositoryProvider>)() -> provider);
			RepositoryLocalServiceUtil.setService(
				TestModelProxyUtil.proxy(
					RepositoryLocalService.class,
					Map.of(
						"fetchRepository",
						TestModelProxyUtil.proxy(Repository.class, Map.of()))));
			new TransactionInvokerUtil().setTransactionInvoker(
				new DirectTransactionInvoker());

			return creator.create(
				30L,
				new DocumentBatchSpec(
					new BatchSpec(count, "Report"), 20L, folderId, "", names,
					null),
				(current, total) -> _progress.add(current + "/" + total));
		}
		finally {
			new TransactionInvokerUtil().setTransactionInvoker(invoker);
			RepositoryLocalServiceUtil.setService(service);
			supplier.set(snapshot, previous);
		}
	}

	private Field _field(Class<?> type, String name) throws Exception {
		Field field = type.getDeclaredField(name);

		field.setAccessible(true);

		return field;
	}

	private RepositoryProvider _provider() {
		List<FileEntry> entries = new ArrayList<>();
		Folder folder = TestModelProxyUtil.proxy(
			Folder.class, Map.of("getName", LDFPortletKeys.DOCUMENT_TEMP_FOLDER_NAME));
		TemporaryFileEntriesCapability capability = _proxy(
			TemporaryFileEntriesCapability.class,
			(proxy, method, args) -> {
				TemporaryFileEntriesScope scope = (TemporaryFileEntriesScope)args[0];

				assertEquals(30L, scope.getUserId());
				assertEquals(
					LDFPortletKeys.DOCUMENT_TEMP_FOLDER_NAME, scope.getFolderPath());

				String name = (String)args[1];

				if (method.getName().equals("deleteTemporaryFileEntry")) {
					_deleted.add(name);

					return null;
				}

				assertEquals(
					"getTemporaryFileEntry", method.getName());

				_loaded.add(name);

				if (name.equals("missing.pdf")) {
					throw _missing;
				}

				FileEntry entry = TestModelProxyUtil.proxy(
					FileEntry.class,
					Map.of(
						"getFileEntryId", entries.size() + 1L, "getTitle", name,
						"getFolder", folder, "getUserId", 30L,
						"getExtension", "pdf", "getMimeType", "application/pdf",
						"getContentStream", _stream, "getSize", 12345L));

				entries.add(entry);

				return entry;
			});
		LocalRepository repository = _proxy(
			LocalRepository.class,
			(proxy, method, args) -> switch (method.getName()) {
				case "getCapability" -> capability;
				case "getFileEntry" -> entries.get(
					Math.toIntExact((Long)args[0]) - 1);
				default -> throw new AssertionError(method);
			});

		return TestModelProxyUtil.proxy(
			RepositoryProvider.class,
			Map.of(
				"getLocalRepository", repository, "getFileEntryLocalRepository",
				repository));
	}

	private <T> T _proxy(Class<T> type, InvocationHandler handler) {
		return type.cast(
			Proxy.newProxyInstance(
				type.getClassLoader(), new Class<?>[] {type}, handler));
	}

	private final List<Object[]> _calls = new ArrayList<>();
	private final List<String> _deleted = new ArrayList<>();
	private Throwable _failure;
	private final FileEntry _first = TestModelProxyUtil.proxy(
		FileEntry.class, Map.of());
	private final List<String> _loaded = new ArrayList<>();
	private final PortalException _missing = new PortalException("expired");
	private final List<String> _progress = new ArrayList<>();
	private final InputStream _stream = InputStream.nullInputStream();

}
