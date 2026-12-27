package com.liferay.support.tools.service.datalist;

import com.liferay.message.boards.model.MBCategory;
import com.liferay.message.boards.service.MBCategoryLocalService;
import com.liferay.portal.kernel.dao.orm.Criterion;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.Order;
import com.liferay.portal.kernel.dao.orm.OrderFactory;
import com.liferay.portal.kernel.dao.orm.OrderFactoryUtil;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactory;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MBCategoriesDataListProviderTest extends DataListProviderTestSupport {

	@BeforeEach
	public void setUp() {
		_orderFactory = OrderFactoryUtil.getOrderFactory();
		_restrictionsFactory = RestrictionsFactoryUtil.getRestrictionsFactory();

		new OrderFactoryUtil().setOrderFactory(
			proxy(
				OrderFactory.class,
				(proxy, method, args) -> {
					_calls.add(method.getName() + " " + args[0]);

					return proxy(Order.class, UNEXPECTED);
				}));
		new RestrictionsFactoryUtil().setRestrictionsFactory(
			proxy(
				RestrictionsFactory.class,
				(proxy, method, args) -> {
					_calls.add(
						method.getName() + " " + args[0] + " " + args[1]);

					return proxy(Criterion.class, UNEXPECTED);
				}));
	}

	@AfterEach
	public void tearDown() {
		new OrderFactoryUtil().setOrderFactory(_orderFactory);
		new RestrictionsFactoryUtil().setRestrictionsFactory(
			_restrictionsFactory);
	}

	@Test
	public void companyCategoriesAreScopedToTheCompanyInModelOrder()
		throws Exception {

		List<MBCategory> expected = new ArrayList<>();

		inject(
			_provider, "_mbCategoryLocalService",
			_mbCategoryLocalService(expected));

		assertSame(expected, _provider.getCompanyCategories(10L));
		assertEquals(
			List.of(
				"eq companyId 10", "add", "asc parentCategoryId", "addOrder",
				"asc name", "addOrder", "dynamicQuery"),
			_calls);
	}

	@Test
	public void ownGroupListsCategories() throws Exception {
		inject(
			_provider, "_mbCategoryLocalService",
			proxy(
				MBCategoryLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getCategories", method.getName());
					assertArrayEquals(new Object[] {20L}, args);

					return List.of(_category());
				}));

		JSONArray options = groupOptions(_provider, 20);

		assertEquals(1, options.length());
		assertOption(options, 0, "News", "30");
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
			_mbCategoryLocalService(List.of(_category())));

		JSONArray options = groupOptions(_provider, 0);

		assertEquals(1, options.length());
		assertOption(options, 0, "News", "30");
		assertEquals(
			List.of(
				"eq companyId 10", "add", "asc parentCategoryId", "addOrder",
				"asc name", "addOrder", "dynamicQuery"),
			_calls);
	}

	private MBCategory _category() {
		return TestModelProxyUtil.proxy(
			MBCategory.class, Map.of("getName", "News", "getCategoryId", 30L));
	}

	private MBCategoryLocalService _mbCategoryLocalService(
		List<MBCategory> mbCategories) {

		DynamicQuery dynamicQuery = proxy(
			DynamicQuery.class,
			(proxy, method, args) -> {
				_calls.add(method.getName());

				return (method.getReturnType() == void.class) ? null : proxy;
			});

		return proxy(
			MBCategoryLocalService.class,
			(proxy, method, args) -> {
				assertEquals("dynamicQuery", method.getName());

				if (args == null) {
					return dynamicQuery;
				}

				assertEquals(1, args.length);
				assertSame(dynamicQuery, args[0]);

				_calls.add("dynamicQuery");

				return mbCategories;
			});
	}

	private final List<String> _calls = new ArrayList<>();
	private OrderFactory _orderFactory;
	private final MBCategoriesDataListProvider _provider =
		new MBCategoriesDataListProvider();
	private RestrictionsFactory _restrictionsFactory;

}
