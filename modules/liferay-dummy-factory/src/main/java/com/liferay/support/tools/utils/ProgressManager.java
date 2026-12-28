package com.liferay.support.tools.utils;

import com.liferay.portal.kernel.util.ProgressTracker;
import com.liferay.portal.kernel.util.ProgressTrackerThreadLocal;
import com.liferay.support.tools.constants.LDFPortletKeys;

import jakarta.portlet.PortletRequest;

public class ProgressManager {

	public static String resolveProgressId(String progressId) {
		if ((progressId == null) || progressId.isEmpty()) {
			return LDFPortletKeys.COMMON_PROGRESS_ID;
		}

		if (!progressId.matches(_PROGRESS_ID_REGEX)) {
			throw new IllegalArgumentException(
				LDFPortletKeys.PROGRESS_ID + " must match " + _PROGRESS_ID_REGEX);
		}

		return progressId;
	}

	public void start(PortletRequest request, String progressId) {
		_request = request;
		_progressTracker = new ProgressTracker(progressId);
		ProgressTrackerThreadLocal.setProgressTracker(_progressTracker);
		_progressTracker.start(request);
	}

	public int percentageCalculation(long index, long numberOfTotal) {
		if (numberOfTotal <= 0) {
			return 0;
		}

		int result = (int)((double)index / numberOfTotal * 100.0);

		return Math.min(result, _THRESHOLD);
	}

	public void trackProgress(long index, long numberOfTotal) {
		if (_progressTracker != null) {
			_progressTracker.setPercent(
				percentageCalculation(index, numberOfTotal));
		}
	}

	public void finish() {
		if ((_progressTracker != null) && (_request != null)) {
			try {
				Thread.sleep(_sleep);
			}
			catch (InterruptedException interruptedException) {
				Thread.currentThread().interrupt();
			}

			_progressTracker.finish(_request);
		}
	}

	private static final String _PROGRESS_ID_REGEX = "[A-Za-z0-9_-]{1,64}";

	private ProgressTracker _progressTracker;
	private PortletRequest _request;
	private long _sleep = 1500;
	private static final int _THRESHOLD = 100;

}
