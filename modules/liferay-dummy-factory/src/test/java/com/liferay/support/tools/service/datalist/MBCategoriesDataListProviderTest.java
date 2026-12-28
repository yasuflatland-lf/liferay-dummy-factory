package com.liferay.support.tools.service.datalist;

import com.liferay.message.boards.model.MBCategory;
import com.liferay.message.boards.service.MBCategoryLocalService;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MBCategoriesDataListProviderTest extends DataListProviderTestSupport {

	@Test
	public void companyCategoriesAreScopedToTheCompanyInModelOrder()
		throws Exception {

		List<MBCategory> expected = new ArrayList<>();

		inject(
			_provider, "_mbCategoryLocalService",
			queryService(MBCategoryLocalService.class, () -> expected));

		assertSame(expected, _provider.getCompanyCategories(10L));
		assertEquals(
			List.of(
				"dynamicQuery()", "eq companyId 10", "add",
				"asc parentCategoryId", "addOrder",
				"asc name", "addOrder", "dynamicQuery"),
			queryCalls);
	}

	@Test
	public void ownGroupListsCategories() throws Exception {
		JSONArray options = _siteOptions(List.of(_category()));

		assertEquals(2, options.length());
		assertOption(options, 0, "ルート", "0");
		assertOption(options, 1, "News", "30");
	}

	@Test
	public void emptySiteListsOnlyRoot() throws Exception {
		JSONArray options = _siteOptions(List.of());

		assertEquals(1, options.length());
		assertOption(options, 0, "ルート", "0");
	}

	@Test
	public void foreignGroupIsRejectedBeforeCategoryQuery() throws Exception {
		inject(
			_provider, "_mbCategoryLocalService",
			proxy(MBCategoryLocalService.class, UNEXPECTED));

		assertForeignGroupRejected(_provider);
	}

	@Test
	public void zeroGroupListsCompanyCategoriesWithoutGroupLookup()
		throws Exception {

		inject(
			_provider, "_mbCategoryLocalService",
			queryService(
				MBCategoryLocalService.class, () -> List.of(_category())));

		JSONArray options = groupOptions(_provider, 0);

		assertEquals(1, options.length());
		assertOption(options, 0, "News", "30");
		assertEquals(
			List.of(
				"dynamicQuery()", "eq companyId 10", "add",
				"asc parentCategoryId", "addOrder",
				"asc name", "addOrder", "dynamicQuery"),
			queryCalls);
	}

	private MBCategory _category() {
		return TestModelProxyUtil.proxy(
			MBCategory.class, Map.of("getName", "News", "getCategoryId", 30L));
	}

	private JSONArray _siteOptions(List<MBCategory> categories)
		throws Exception {

		inject(
			_provider, "_mbCategoryLocalService",
			proxy(
				MBCategoryLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getCategories", method.getName());
					assertArrayEquals(new Object[] {20L}, args);

					return categories;
				}));

		return localizedGroupOptions(_provider, 20, "root", "ルート");
	}

	private final MBCategoriesDataListProvider _provider =
		new MBCategoriesDataListProvider();

}
