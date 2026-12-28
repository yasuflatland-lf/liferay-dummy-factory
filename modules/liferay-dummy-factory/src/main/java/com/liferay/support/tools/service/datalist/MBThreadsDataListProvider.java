package com.liferay.support.tools.service.datalist;

import com.liferay.message.boards.constants.MBCategoryConstants;
import com.liferay.message.boards.model.MBThread;
import com.liferay.message.boards.service.MBThreadLocalService;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.OrderFactoryUtil;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.support.tools.service.CompanyScopedIds;
import com.liferay.support.tools.service.DataListProvider;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = DataListProvider.class)
public class MBThreadsDataListProvider implements DataListProvider {

	@Override
	public JSONArray getOptions(long companyId, String type) {
		return JSONFactoryUtil.createJSONArray();
	}

	@Override
	public JSONArray getOptions(
			long companyId, String type,
			HttpServletRequest httpServletRequest)
		throws Exception {

		JSONArray jsonArray = JSONFactoryUtil.createJSONArray();

		long groupId = ParamUtil.getLong(httpServletRequest, "groupId", 0);

		if (groupId > 0) {
			_companyScopedIds.group(companyId, "groupId", groupId);
		}

		DynamicQuery dynamicQuery = _mbThreadLocalService.dynamicQuery();

		dynamicQuery.add(RestrictionsFactoryUtil.eq("companyId", companyId));

		if (groupId > 0) {
			dynamicQuery.add(RestrictionsFactoryUtil.eq("groupId", groupId));
		}

		dynamicQuery.add(
			RestrictionsFactoryUtil.ne(
				"categoryId", MBCategoryConstants.DISCUSSION_CATEGORY_ID));
		dynamicQuery.addOrder(OrderFactoryUtil.desc("priority"));
		dynamicQuery.addOrder(OrderFactoryUtil.desc("lastPostDate"));

		List<MBThread> threads = _mbThreadLocalService.dynamicQuery(dynamicQuery);

		for (MBThread thread : threads) {
			jsonArray.put(createOption(thread.getTitle(), thread.getThreadId()));
		}

		return jsonArray;
	}

	@Override
	public String[] getSupportedTypes() {
		return new String[] {"mb-threads"};
	}

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private MBThreadLocalService _mbThreadLocalService;

}
