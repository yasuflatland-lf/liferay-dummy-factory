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

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MBCategoriesDataListProviderTest {

	@BeforeEach
	public void setUp() {
		_orderFactory = OrderFactoryUtil.getOrderFactory();
		_restrictionsFactory = RestrictionsFactoryUtil.getRestrictionsFactory();

		new OrderFactoryUtil().setOrderFactory(
			_proxy(
				OrderFactory.class,
				(proxy, method, args) -> {
					_calls.add(method.getName() + " " + args[0]);

					return _proxy(Order.class, _UNEXPECTED);
				}));
		new RestrictionsFactoryUtil().setRestrictionsFactory(
			_proxy(
				RestrictionsFactory.class,
				(proxy, method, args) -> {
					_calls.add(
						method.getName() + " " + args[0] + " " + args[1]);

					return _proxy(Criterion.class, _UNEXPECTED);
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
		MBCategoriesDataListProvider provider =
			new MBCategoriesDataListProvider();

		Field field = MBCategoriesDataListProvider.class.getDeclaredField(
			"_mbCategoryLocalService");

		field.setAccessible(true);
		field.set(provider, _mbCategoryLocalService(expected));

		assertSame(expected, provider.getCompanyCategories(10L));
		assertEquals(
			List.of(
				"eq companyId 10", "add", "asc parentCategoryId", "addOrder",
				"asc name", "addOrder", "dynamicQuery"),
			_calls);
	}

	private MBCategoryLocalService _mbCategoryLocalService(
		List<MBCategory> mbCategories) {

		DynamicQuery dynamicQuery = _proxy(
			DynamicQuery.class,
			(proxy, method, args) -> {
				_calls.add(method.getName());

				return (method.getReturnType() == void.class) ? null : proxy;
			});

		return _proxy(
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

	private <T> T _proxy(Class<T> clazz, InvocationHandler invocationHandler) {
		return clazz.cast(
			Proxy.newProxyInstance(
				clazz.getClassLoader(), new Class<?>[] {clazz},
				invocationHandler));
	}

	private static final InvocationHandler _UNEXPECTED =
		(proxy, method, args) -> {
			throw new AssertionError(method);
		};

	private final List<String> _calls = new ArrayList<>();
	private OrderFactory _orderFactory;
	private RestrictionsFactory _restrictionsFactory;

}
