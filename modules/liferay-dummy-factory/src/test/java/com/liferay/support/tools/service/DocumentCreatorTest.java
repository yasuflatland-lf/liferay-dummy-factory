package com.liferay.support.tools.service;

import com.liferay.document.library.kernel.service.DLAppLocalService;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Repository;
import com.liferay.portal.kernel.module.service.Snapshot;
import com.liferay.portal.kernel.repository.LocalRepository;
import com.liferay.portal.kernel.repository.RepositoryProvider;
import com.liferay.portal.kernel.repository.RepositoryProviderUtil;
import com.liferay.portal.kernel.repository.capabilities.TemporaryFileEntriesCapability;
import com.liferay.portal.kernel.repository.model.FileEntry;
import com.liferay.portal.kernel.repository.model.Folder;
import com.liferay.portal.kernel.service.RepositoryLocalService;
import com.liferay.portal.kernel.service.RepositoryLocalServiceUtil;
import com.liferay.portal.kernel.transaction.TransactionInvoker;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.io.InputStream;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class DocumentCreatorTest {

	@Test
	void uploadedFileUsesDisplayTitleWithoutExtension() throws Throwable {
		Assertions.assertTrue(_create(1, "template.pdf").success());

		Object[] args = _calls.get(0);

		Assertions.assertEquals("Report 1.pdf", args[4]);
		Assertions.assertEquals("Report 1", args[6]);
	}

	@Test
	void missingUploadPreservesOtherUploadsAndRejectsBatch() {
		IllegalArgumentException exception = Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _create(2, "template.pdf", "missing.pdf"));

		Assertions.assertTrue(exception.getMessage().contains("missing.pdf"));
		Assertions.assertSame(_missing, exception.getCause());
		Assertions.assertTrue(_calls.isEmpty());
		Assertions.assertTrue(_deleted.isEmpty());
	}

	@Test
	void blankNamesAreIgnoredAmongUploads() throws Throwable {
		Assertions.assertTrue(_create(1, "", "template.pdf", " ").success());
		Assertions.assertEquals(List.of("template.pdf"), _loaded);
		Assertions.assertEquals("Report 1.pdf", _calls.get(0)[4]);
	}

	@Test
	void onlyBlankNamesGenerateTextPlaceholders() throws Throwable {
		Assertions.assertTrue(_create(2, "", " ").success());
		Assertions.assertTrue(_loaded.isEmpty());
		Assertions.assertEquals(2, _calls.size());

		for (int i = 0; i < 2; i++) {
			Object[] args = _calls.get(i);

			Assertions.assertEquals("Report " + (i + 1) + ".txt", args[4]);
			Assertions.assertEquals("text/plain", args[5]);
			Assertions.assertInstanceOf(byte[].class, args[10]);
		}
	}

	@Test
	void portalExceptionSkipsDocumentAndReportsCause() throws Throwable {
		_failure = new PortalException("quota exceeded");

		BatchResult<FileEntry> result = _create(3);

		Assertions.assertFalse(result.success());
		Assertions.assertEquals(3, result.requested());
		Assertions.assertEquals(2, result.count());
		Assertions.assertEquals(1, result.skipped());
		Assertions.assertEquals(List.of("1/3", "2/3", "3/3"), _progress);
		Assertions.assertEquals(
			"Created 2 of 3 documents; 1 skipped (last: quota exceeded).",
			result.error());
	}

	@Test
	void runtimeFailureKeepsFirstDocumentAndDeletesUploads() throws Throwable {
		_failure = new RuntimeException("storage unavailable");

		BatchResult<FileEntry> result = _create(3, "a.pdf", "b.pdf");

		Assertions.assertFalse(result.success());
		Assertions.assertEquals(3, result.requested());
		Assertions.assertEquals(1, result.count());
		Assertions.assertEquals(List.of(_first), result.items());
		Assertions.assertEquals(0, result.skipped());
		Assertions.assertTrue(result.error().contains(_failure.getMessage()));
		Assertions.assertEquals(2, _calls.size());
		_assertDeletedOnce();
	}

	@Test
	void successfulBatchDeletesUploads() throws Throwable {
		Assertions.assertTrue(_create(3, "a.pdf", "b.pdf").success());
		_assertDeletedOnce();
	}

	private void _assertDeletedOnce() {
		Assertions.assertEquals(
			List.of("a.pdf", "b.pdf"), _deleted.stream().sorted().toList());
	}

	private BatchResult<FileEntry> _create(int count, String... names)
		throws Throwable {

		DocumentCreator creator = new DocumentCreator();

		_field(DocumentCreator.class, "_companyScopedIds").set(
			creator, new LocalIds());
		_field(DocumentCreator.class, "_dlAppLocalService").set(
			creator,
			_proxy(
				DLAppLocalService.class,
				(proxy, method, args) -> {
					Assertions.assertEquals("addFileEntry", method.getName());

					_calls.add(args);

					if ((_calls.size() == 2) && (_failure != null)) {
						throw _failure;
					}

					return (_calls.size() == 1) ? _first :
						TestModelProxyUtil.proxy(FileEntry.class, Map.of());
				}));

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
					new BatchSpec(count, "Report"), 20L, 0L, "", names, null),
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
		Folder folder = TestModelProxyUtil.proxy(Folder.class, Map.of());
		TemporaryFileEntriesCapability capability = _proxy(
			TemporaryFileEntriesCapability.class,
			(proxy, method, args) -> {
				String name = (String)args[1];

				if (method.getName().equals("deleteTemporaryFileEntry")) {
					_deleted.add(name);

					return null;
				}

				Assertions.assertEquals(
					"getTemporaryFileEntry", method.getName());

				_loaded.add(name);

				if (name.equals("missing.pdf")) {
					throw _missing;
				}

				FileEntry entry = TestModelProxyUtil.proxy(
					FileEntry.class,
					Map.of(
						"getFileEntryId", entries.size() + 1L, "getTitle", name,
						"getFolder", folder,
						"getExtension", "pdf", "getMimeType", "application/pdf",
						"getContentStream", InputStream.nullInputStream()));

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
	private Exception _failure;
	private final FileEntry _first = TestModelProxyUtil.proxy(
		FileEntry.class, Map.of());
	private final List<String> _loaded = new ArrayList<>();
	private final PortalException _missing = new PortalException("expired");
	private final List<String> _progress = new ArrayList<>();

	private static class LocalIds extends CompanyScopedIds {

		@Override
		public long companyId(long userId) {
			return 10L;
		}

		@Override
		public void group(long companyId, String parameter, long id) {
		}

	}

}
