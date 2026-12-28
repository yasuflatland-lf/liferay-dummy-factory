package com.liferay.support.tools.portlet.actions;

import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.support.tools.constants.LDFPortletKeys;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.BatchSpec;
import com.liferay.support.tools.utils.ProgressManager;

import jakarta.portlet.ResourceRequest;

import jakarta.servlet.http.HttpServletRequest;

import java.math.BigInteger;

import java.util.Arrays;
import java.util.function.Function;

class ResourceCommandUtil {

	static boolean optBoolean(
		JSONObject data, String key, boolean defaultValue) {

		return GetterUtil.getBoolean(
			optString(data, key, String.valueOf(defaultValue)));
	}

	static String optString(JSONObject data, String key, String defaultValue) {
		String value = data.getString(key);

		if ((value == null) || value.isBlank()) {
			return defaultValue;
		}

		return value;
	}

	static BatchSpec parseBatchSpec(JSONObject data) {
		return new BatchSpec(parseCount(data), data.getString("baseName"));
	}

	static int parseCount(JSONObject data) {
		try {
			BigInteger count = new BigInteger(data.getString("count").trim());

			return count.max(
				BigInteger.valueOf(Integer.MIN_VALUE)
			).min(
				BigInteger.valueOf(Integer.MAX_VALUE)
			).intValue();
		}
		catch (NumberFormatException numberFormatException) {
			return 0;
		}
	}

	static String[] readStringList(JSONObject data, String key) {
		JSONArray array = data.getJSONArray(key);

		if (array == null) {
			return splitValues(data.getString(key), ",");
		}

		String[] values = new String[array.length()];

		for (int i = 0; i < values.length; i++) {
			if (!(array.get(i) instanceof String value) ||
				value.trim().isBlank()) {

				throw new IllegalArgumentException(
					key + " entries must be non-blank strings");
			}

			values[i] = value.trim();
		}

		return values;
	}

	static void setErrorResponse(JSONObject responseJson, Throwable throwable) {
		String message = throwable.getMessage();

		responseJson.put(
			"error",
			(message != null) ? message : "An unexpected error occurred");
		responseJson.put("success", false);
	}

	static String[] splitValues(String value, String separatorRegex) {
		return Arrays.stream(
			value.split(separatorRegex)
		).map(
			String::trim
		).filter(
			token -> !token.isBlank()
		).toArray(
			String[]::new
		);
	}

	static <T> JSONObject toJson(
		BatchResult<T> result, Function<T, JSONObject> itemMapper) {

		JSONArray itemsArray = JSONFactoryUtil.createJSONArray();

		for (T item : result.items()) {
			itemsArray.put(itemMapper.apply(item));
		}

		JSONObject json = JSONFactoryUtil.createJSONObject();

		json.put("count", result.count());
		json.put("items", itemsArray);
		json.put("requested", result.requested());
		json.put("skipped", result.skipped());
		json.put("success", result.success());

		if (!result.success()) {
			json.put("error", result.error());
		}

		return json;
	}

	static void validateCount(int count) {
		BatchSpec.validateCount(count);
	}

	static String getProgressId(ResourceRequest resourceRequest, Portal portal) {
		HttpServletRequest httpServletRequest =
			portal.getOriginalServletRequest(
				portal.getHttpServletRequest(resourceRequest));

		return ProgressManager.resolveProgressId(
			httpServletRequest.getParameter(LDFPortletKeys.PROGRESS_ID));
	}

	static void validateNotEmpty(String value, String fieldName) {
		if ((value == null) || value.isEmpty()) {
			throw new IllegalArgumentException(
				fieldName + " must not be empty");
		}
	}

	static void validatePositiveId(long id, String fieldName) {
		if (id <= 0) {
			throw new IllegalArgumentException(
				fieldName + " must be greater than 0");
		}
	}

	static long parseOptionalId(JSONObject data, String key) {
		String value = data.getString(key);

		if ((value == null) || value.isBlank()) {
			return 0;
		}

		try {
			return Long.parseLong(value.trim());
		}
		catch (NumberFormatException exception) {
			throw new IllegalArgumentException(
				key + " must be a long", exception);
		}
	}

	static int parseOptionalInt(
		JSONObject data, String key, int defaultValue) {

		String value = data.getString(key);

		if ((value == null) || value.isBlank()) {
			return defaultValue;
		}

		try {
			return Integer.parseInt(value.trim());
		}
		catch (NumberFormatException exception) {
			throw new IllegalArgumentException(
				key + " must be an integer", exception);
		}
	}

}
