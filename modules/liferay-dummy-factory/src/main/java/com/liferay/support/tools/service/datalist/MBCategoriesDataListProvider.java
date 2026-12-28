package com.liferay.support.tools.service.datalist;

import com.liferay.message.boards.constants.MBCategoryConstants;
import com.liferay.message.boards.model.MBCategory;
import com.liferay.message.boards.service.MBCategoryLocalService;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.OrderFactoryUtil;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.support.tools.service.CompanyScopedIds;
import com.liferay.support.tools.service.DataListProvider;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = DataListProvider.class)
public class MBCategoriesDataListProvider implements DataListProvider {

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

		long groupId = ParamUtil.getLong(httpServletRequest, "groupId");

		List<MBCategory> categories;

		if (groupId > 0) {
			_companyScopedIds.group(companyId, "groupId", groupId);

			jsonArray.put(
				createOption(
					_language.get(httpServletRequest, "root"),
					MBCategoryConstants.DEFAULT_PARENT_CATEGORY_ID));

			categories = _mbCategoryLocalService.getCategories(groupId);
		}
		else {
			categories = getCompanyCategories(companyId);
		}

		for (MBCategory category : categories) {
			jsonArray.put(
				createOption(category.getName(), category.getCategoryId()));
		}

		return jsonArray;
	}

	@Override
	public String[] getSupportedTypes() {
		return new String[] {"mb-categories"};
	}

	List<MBCategory> getCompanyCategories(long companyId) {
		DynamicQuery dynamicQuery = _mbCategoryLocalService.dynamicQuery();

		dynamicQuery.add(RestrictionsFactoryUtil.eq("companyId", companyId));
		dynamicQuery.addOrder(OrderFactoryUtil.asc("parentCategoryId"));
		dynamicQuery.addOrder(OrderFactoryUtil.asc("name"));

		return _mbCategoryLocalService.dynamicQuery(dynamicQuery);
	}

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private Language _language;

	@Reference
	private MBCategoryLocalService _mbCategoryLocalService;

}
