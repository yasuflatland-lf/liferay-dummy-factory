package com.liferay.support.tools.service;

import java.lang.reflect.Field;

final class CreatorTestSupport {

	static void inject(Object target, String fieldName, Object value)
		throws ReflectiveOperationException {

		Field field = target.getClass().getDeclaredField(fieldName);

		field.setAccessible(true);
		field.set(target, value);
	}

	private CreatorTestSupport() {
	}

	static class AcceptingIds extends CompanyScopedIds {

		@Override
		public long companyId(long userId) {
			return 10L;
		}

		@Override
		public void ddmStructure(long companyId, String parameter, long id) {
		}

		@Override
		public void ddmTemplate(long companyId, String parameter, long id) {
		}

		@Override
		public void dlFolder(long companyId, String parameter, long id) {
		}

		@Override
		public void group(long companyId, String parameter, long id) {
		}

		@Override
		public void journalFolder(long companyId, String parameter, long id) {
		}

		@Override
		public void layoutSetPrototype(
				long companyId, String parameter, long id) {
		}

		@Override
		public void mbCategory(long companyId, String parameter, long id) {
		}

		@Override
		public void organization(long companyId, String parameter, long id) {
		}

		@Override
		public void role(long companyId, String parameter, long id) {
		}

		@Override
		public void thread(long companyId, String parameter, long id) {
		}

		@Override
		public void user(long companyId, String parameter, long id) {
		}

		@Override
		public void userGroup(long companyId, String parameter, long id) {
		}

		@Override
		public void vocabulary(long companyId, String parameter, long id) {
		}

	}

}
