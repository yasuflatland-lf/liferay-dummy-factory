package com.liferay.support.tools.service;

import com.liferay.document.library.kernel.service.DLAppLocalService;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.repository.model.FileEntry;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.util.ContentTypes;
import com.liferay.portal.kernel.util.TempFileEntryUtil;
import com.liferay.support.tools.constants.LDFPortletKeys;
import com.liferay.support.tools.utils.ProgressCallback;

import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = DocumentCreator.class)
public class DocumentCreator {

	public BatchResult<FileEntry> create(
			long userId, DocumentBatchSpec spec, ProgressCallback progress)
		throws Throwable {

		long groupId = spec.groupId();
		long folderId = spec.folderId();
		String description = spec.description();
		String[] uploadedFiles = spec.uploadedFiles();
		AssetTagNames tags = spec.tags();

		long companyId = _companyScopedIds.companyId(userId);

		_companyScopedIds.group(companyId, "groupId", groupId);

		if (folderId != 0) {
			_companyScopedIds.dlFolder(
				companyId, groupId, "folderId", folderId);
		}

		List<FileEntry> tempFileEntries = _loadTempFiles(
			groupId, userId, uploadedFiles);

		try {
			return BatchRunner.run(
				spec.batch(), NamingPolicy.DISPLAY, "documents",
				BatchRunner.SkipRule.of(PortalException.class), progress,
				(title, index) -> {
					ServiceContext serviceContext = _newServiceContext(
						userId, companyId, groupId, tags);

					if (tempFileEntries.isEmpty()) {
						byte[] content = ("Test document: " + title).getBytes(
							StandardCharsets.UTF_8);

						return _dlAppLocalService.addFileEntry(
							null, userId, groupId, folderId, title + ".txt",
							ContentTypes.TEXT_PLAIN, title, "", description, "",
							content, null, null, null, serviceContext);
					}

					FileEntry template = _getRandomFileEntry(tempFileEntries);
					String sourceFileName = title + "." + template.getExtension();

					return _dlAppLocalService.addFileEntry(
						null, userId, groupId, folderId, sourceFileName,
						template.getMimeType(), title, "", description, "",
						template.getContentStream(), template.getSize(), null,
						null, null, serviceContext);
				});
		}
		finally {
			_cleanupTempFiles(tempFileEntries);
		}
	}

	private ServiceContext _newServiceContext(
		long userId, long companyId, long groupId, AssetTagNames tags) {

		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setCompanyId(companyId);
		serviceContext.setScopeGroupId(groupId);
		serviceContext.setUserId(userId);

		if (!tags.isEmpty()) {
			serviceContext.setAssetTagNames(tags.toArray());
		}

		return serviceContext;
	}

	private void _cleanupTempFiles(List<FileEntry> entries) {
		for (FileEntry entry : entries) {
			try {
				TempFileEntryUtil.deleteTempFileEntry(entry.getFileEntryId());
			}
			catch (Exception e) {
				_log.warn(
					"Failed to delete temp file entry " +
						entry.getFileEntryId() + ": " + e.getMessage(),
					e);
			}
		}
	}

	private FileEntry _getRandomFileEntry(List<FileEntry> entries) {
		int index = ThreadLocalRandom.current().nextInt(entries.size());

		return entries.get(index);
	}

	private List<FileEntry> _loadTempFiles(
			long groupId, long userId, String[] fileNames) {

		List<FileEntry> entries = new ArrayList<>();

		if ((fileNames == null) || (fileNames.length == 0)) {
			return entries;
		}

		for (String name : fileNames) {
			if ((name == null) || name.isBlank()) {
				continue;
			}

			try {
				entries.add(
					TempFileEntryUtil.getTempFileEntry(
						groupId, userId,
						LDFPortletKeys.DOCUMENT_TEMP_FOLDER_NAME, name));
			}
			catch (Exception e) {
				String message = "Temp file '" + name + "' could not be loaded";

				_log.warn(message, e);

				throw new IllegalArgumentException(message, e);
			}
		}

		return entries;
	}

	private static final Log _log = LogFactoryUtil.getLog(
		DocumentCreator.class);

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private DLAppLocalService _dlAppLocalService;

}
