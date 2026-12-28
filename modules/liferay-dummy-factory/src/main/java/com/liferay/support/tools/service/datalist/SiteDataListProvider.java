package com.liferay.support.tools.service.datalist;

import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.GroupConstants;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.support.tools.service.DataListProvider;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = DataListProvider.class)
public class SiteDataListProvider implements DataListProvider {

	@Override
	public JSONArray getOptions(long companyId, String type) {
		JSONArray jsonArray = JSONFactoryUtil.createJSONArray();

		List<Group> groups = _groupLocalService.getGroups(
			companyId, GroupConstants.ANY_PARENT_GROUP_ID, true);

		Map<Long, Group> groupsById = new HashMap<>();

		for (Group group : groups) {
			groupsById.put(group.getGroupId(), group);
		}

		Map<Long, String> descriptiveNames = new HashMap<>();
		Map<Long, String> paths = new HashMap<>();

		for (Group group : groups) {
			if (!group.isActive() || group.isStagingGroup()) {
				continue;
			}

			String path = _getPath(group, groupsById, descriptiveNames);

			if (path != null) {
				paths.put(group.getGroupId(), path);
			}
		}

		paths.entrySet(
		).stream(
		).sorted(
			Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER)
		).forEach(
			entry -> jsonArray.put(
				createOption(entry.getValue(), entry.getKey()))
		);

		return jsonArray;
	}

	@Override
	public String[] getSupportedTypes() {
		return new String[] {"sites"};
	}

	private String _getDescriptiveName(
		Group group, Map<Long, String> descriptiveNames) {

		long groupId = group.getGroupId();

		if (!descriptiveNames.containsKey(groupId)) {
			descriptiveNames.put(groupId, _getDescriptiveName(group));
		}

		return descriptiveNames.get(groupId);
	}

	private String _getDescriptiveName(Group group) {
		try {
			return group.getDescriptiveName();
		}
		catch (PortalException portalException) {
			if (_log.isDebugEnabled()) {
				_log.debug(
					"Unable to get descriptive name for group " +
						group.getGroupId() + ", using name as fallback",
					portalException);
			}

			return group.getName();
		}
	}

	private String _getPath(
		Group group, Map<Long, Group> groupsById,
		Map<Long, String> descriptiveNames) {

		String path = _getDescriptiveName(group, descriptiveNames);

		while (group.getParentGroupId() !=
					GroupConstants.DEFAULT_PARENT_GROUP_ID) {

			group = groupsById.get(group.getParentGroupId());

			if (group == null) {
				return null;
			}

			path = _getDescriptiveName(group, descriptiveNames) + " / " + path;
		}

		return path;
	}

	private static final Log _log = LogFactoryUtil.getLog(
		SiteDataListProvider.class);

	@Reference
	private GroupLocalService _groupLocalService;

}
