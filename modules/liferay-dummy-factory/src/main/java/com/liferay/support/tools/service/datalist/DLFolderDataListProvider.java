package com.liferay.support.tools.service.datalist;

import com.liferay.document.library.kernel.model.DLFolder;
import com.liferay.document.library.kernel.model.DLFolderConstants;
import com.liferay.document.library.kernel.service.DLFolderLocalService;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.support.tools.service.CompanyScopedIds;
import com.liferay.support.tools.service.DataListProvider;

import jakarta.servlet.http.HttpServletRequest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = DataListProvider.class)
public class DLFolderDataListProvider implements DataListProvider {

	@Override
	public JSONArray getOptions(long companyId, String type) {
		return JSONFactoryUtil.createJSONArray();
	}

	@Override
	public JSONArray getOptions(
		long companyId, String type,
		HttpServletRequest httpServletRequest) {

		JSONArray jsonArray = JSONFactoryUtil.createJSONArray();

		jsonArray.put(
			createOption(
				_language.get(httpServletRequest, "root-folder"),
				DLFolderConstants.DEFAULT_PARENT_FOLDER_ID));

		long groupId = ParamUtil.getLong(httpServletRequest, "groupId", 0);

		if (groupId <= 0) {
			return jsonArray;
		}

		_companyScopedIds.group(companyId, "groupId", groupId);

		DynamicQuery dynamicQuery = _dlFolderLocalService.dynamicQuery();

		dynamicQuery.add(RestrictionsFactoryUtil.eq("groupId", groupId));
		dynamicQuery.add(RestrictionsFactoryUtil.eq("hidden", false));
		dynamicQuery.add(
			RestrictionsFactoryUtil.ne(
				"status", WorkflowConstants.STATUS_IN_TRASH));

		List<DLFolder> folders = _dlFolderLocalService.dynamicQuery(dynamicQuery);
		Map<Long, DLFolder> foldersById = new HashMap<>();

		for (DLFolder folder : folders) {
			foldersById.put(folder.getFolderId(), folder);
		}

		Map<Long, String> paths = new HashMap<>();

		for (DLFolder folder : folders) {
			String path = _getPath(folder, foldersById);

			if (path != null) {
				paths.put(folder.getFolderId(), path);
			}
		}

		paths.entrySet(
		).stream(
		).sorted(
			Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER)
		).forEach(
			entry -> jsonArray.put(createOption(entry.getValue(), entry.getKey()))
		);

		return jsonArray;
	}

	@Override
	public String[] getSupportedTypes() {
		return new String[] {"folders"};
	}

	private String _getPath(DLFolder folder, Map<Long, DLFolder> foldersById) {
		String path = folder.getName();

		while (folder.getParentFolderId() !=
					DLFolderConstants.DEFAULT_PARENT_FOLDER_ID) {

			folder = foldersById.get(folder.getParentFolderId());

			if (folder == null) {
				// An ancestor is hidden or in the trash.
				return null;
			}

			path = folder.getName() + "/" + path;
		}

		return path;
	}

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private DLFolderLocalService _dlFolderLocalService;

	@Reference
	private Language _language;

}
