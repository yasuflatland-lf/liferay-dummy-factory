package com.liferay.support.tools.service;

import com.liferay.message.boards.model.MBMessage;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.ModelHints;
import com.liferay.portal.kernel.model.ModelHintsUtil;
import com.liferay.portal.kernel.model.VirtualHost;

import java.lang.reflect.Proxy;

import java.util.Map;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

class ModelHintsExtension implements BeforeEachCallback, AfterEachCallback {

	@Override
	public void afterEach(ExtensionContext context) {
		new ModelHintsUtil().setModelHints(_previous);
	}

	@Override
	public void beforeEach(ExtensionContext context) {
		_previous = ModelHintsUtil.getModelHints();

		new ModelHintsUtil().setModelHints(
			(ModelHints)Proxy.newProxyInstance(
				ModelHints.class.getClassLoader(), new Class<?>[] {ModelHints.class},
				(proxy, method, args) -> {
					if (!method.getName().equals("getMaxLength")) {
						throw new AssertionError(method);
					}

					Map<String, Integer> fields = _limits.get(args[0]);

					if ((fields == null) || !fields.containsKey(args[1])) {
						throw new AssertionError(args[0] + "." + args[1]);
					}

					return fields.get(args[1]);
				}));
	}

	private static final Map<String, Map<String, Integer>> _limits = Map.of(
		MBMessage.class.getName(), Map.of("subject", 255),
		Company.class.getName(), Map.of("webId", 75, "mx", 200),
		VirtualHost.class.getName(), Map.of("hostname", 200));

	private ModelHints _previous;

}
