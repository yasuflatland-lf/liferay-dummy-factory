package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class WebContentBatchSpecTest {

	@Test
	void allFieldsPreserved() {
		WebContentBatchSpec spec = _builder().build();

		assertEquals(5, spec.batch().count());
		assertEquals("Article", spec.batch().baseName());
		assertArrayEquals(new long[] {123L}, spec.groupIds());
		assertEquals(42L, spec.folderId());
		assertArrayEquals(new String[] {"en_US"}, spec.locales());
		assertTrue(spec.neverExpire());
		assertFalse(spec.neverReview());
		assertEquals(WebContentMode.SIMPLE, spec.mode());
		assertEquals("<p>hello</p>", spec.baseArticle());
		assertEquals(7, spec.titleWords());
		assertEquals(4, spec.totalParagraphs());
		assertEquals(5, spec.randomAmount());
		assertEquals("http://example.com/img.png", spec.linkLists());
		assertEquals(100L, spec.ddmStructureId());
		assertEquals(200L, spec.ddmTemplateId());
	}

	@Test
	void nullGroupIdsNormalisedToEmpty() {
		WebContentBatchSpec spec = _builder().groupIds(null).build();

		assertArrayEquals(new long[0], spec.groupIds());
	}

	@Test
	void nullLocalesNormalisedToEmpty() {
		WebContentBatchSpec spec = _builder().locales(null).build();

		assertArrayEquals(new String[0], spec.locales());
	}

	@Test
	void rejectsDuplicateLocale() {
		_assertInvalidLocales("en_US", "en_US");
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", " \t "})
	void rejectsBlankLocale(String locale) {
		_assertInvalidLocales("en_US", locale);
	}

	@Test
	void nullBaseArticleNormalisedToEmpty() {
		WebContentBatchSpec spec = _builder().mode(
			WebContentMode.DUMMY
		).baseArticle(null).build();

		assertEquals("", spec.baseArticle());
	}

	@Test
	void nullLinkListsNormalisedToEmpty() {
		WebContentBatchSpec spec = _builder().linkLists(null).build();

		assertEquals("", spec.linkLists());
	}

	@Test
	void customValuesPreserved() {
		WebContentBatchSpec spec = new WebContentBatchSpec(
			new BatchSpec(10, "WC"),
			new long[] {1L, 2L, 3L},
			99L,
			new String[] {"ja_JP", "en_US"},
			false,
			true,
			WebContentMode.STRUCTURE_TEMPLATE,
			"custom-article",
			10,
			8,
			6,
			"http://link1\nhttp://link2",
			500L,
			600L,
			AssetTagNames.EMPTY);

		assertEquals(10, spec.batch().count());
		assertEquals("WC", spec.batch().baseName());
		assertArrayEquals(new long[] {1L, 2L, 3L}, spec.groupIds());
		assertEquals(99L, spec.folderId());
		assertArrayEquals(
			new String[] {"ja_JP", "en_US"}, spec.locales());
		assertFalse(spec.neverExpire());
		assertTrue(spec.neverReview());
		assertEquals(WebContentMode.STRUCTURE_TEMPLATE, spec.mode());
		assertEquals("custom-article", spec.baseArticle());
		assertEquals(10, spec.titleWords());
		assertEquals(8, spec.totalParagraphs());
		assertEquals(6, spec.randomAmount());
		assertEquals("http://link1\nhttp://link2", spec.linkLists());
		assertEquals(500L, spec.ddmStructureId());
		assertEquals(600L, spec.ddmTemplateId());
	}

	@Test
	void composedBatchSpecValidation() {
		assertThrows(
			IllegalArgumentException.class,
			() -> _builder().batch(new BatchSpec(0, "Bad")).build());

		assertThrows(
			IllegalArgumentException.class,
			() -> _builder().batch(new BatchSpec(1, null)).build());

		assertThrows(
			IllegalArgumentException.class,
			() -> _builder().batch(new BatchSpec(1, "")).build());
	}

	@Test
	void totalAcrossSitesAtCapAccepted() {
		WebContentBatchSpec spec = _builder().batch(
			new BatchSpec(500, "Article")
		).groupIds(
			new long[] {1L, 2L}
		).build();

		assertEquals(500, spec.batch().count());
		assertEquals(2, spec.groupIds().length);
	}

	@ParameterizedTest
	@NullSource
	@EnumSource(value = WebContentMode.class, names = "SIMPLE")
	void totalAcrossSitesAboveCapRejected(WebContentMode mode) {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _builder().mode(mode).batch(
				new BatchSpec(600, "Article")
			).groupIds(
				new long[] {1L, 2L}
			).build());

		assertEquals(
			"count multiplied by the number of groupIds must be less than " +
				"or equal to 1000",
			exception.getMessage());
	}

	@Test
	void rejectsNullMode() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class, () -> _builder().mode(null).build());

		assertEquals("mode is required", exception.getMessage());
	}

	@ParameterizedTest
	@CsvSource({
		"0, 50, ddmStructureId", "-1, 50, ddmStructureId",
		"40, 0, ddmTemplateId", "40, -1, ddmTemplateId",
		"0, 0, ddmStructureId"
	})
	void rejectsNonPositiveIdsForStructureTemplate(
		long structureId, long templateId, String field) {

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _builder().mode(
				WebContentMode.STRUCTURE_TEMPLATE
			).ids(
				structureId, templateId
			).build());

		assertEquals(field + " must be a positive number", exception.getMessage());
	}

	@ParameterizedTest
	@EnumSource(value = WebContentMode.class, names = {"SIMPLE", "DUMMY"})
	void acceptsZeroIdsForBasicStructure(WebContentMode mode) {
		WebContentBatchSpec spec = _builder().mode(mode).ids(0, 0).build();

		assertEquals(0L, spec.ddmStructureId());
		assertEquals(0L, spec.ddmTemplateId());
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"  "})
	void simpleRejectsBlankArticle(String article) {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _builder().baseArticle(article).build());

		assertEquals(
			"baseArticle is required when createContentsType is 0",
			exception.getMessage());
	}

	@ParameterizedTest
	@CsvSource({
		"0, 1, 0, titleWords must be greater than 0",
		"-1, 1, 0, titleWords must be greater than 0",
		"1, 0, 0, totalParagraphs must be greater than 0",
		"1, -1, 0, totalParagraphs must be greater than 0",
		"1, 1, -1, randomAmount must be greater than or equal to 0"
	})
	void dummyRejectsInvalidNumbers(
		int words, int paragraphs, int random, String message) {

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _builder().mode(WebContentMode.DUMMY).dummySettings(
				words, paragraphs, random
			).build());

		assertEquals(message, exception.getMessage());
	}

	@Test
	void dummyAcceptsMinimumValuesAndBlankArticle() {
		WebContentBatchSpec spec = _builder().mode(
			WebContentMode.DUMMY
		).baseArticle("  ").dummySettings(1, 1, 0).build();

		assertEquals(1, spec.titleWords());
		assertEquals(1, spec.totalParagraphs());
		assertEquals(0, spec.randomAmount());
	}

	@ParameterizedTest
	@CsvSource({"SIMPLE, body", "STRUCTURE_TEMPLATE, '  '"})
	void ignoresInactiveFields(WebContentMode mode, String article) {
		WebContentBatchSpec spec = _builder().mode(mode).baseArticle(
			article
		).dummySettings(-1, -1, -1).build();

		assertEquals(mode, spec.mode());
	}

	@Test
	void defaultsForDummyMode() {
		WebContentBatchSpec spec = new WebContentBatchSpec(
			new BatchSpec(1, "Dummy"),
			new long[] {10L},
			0L,
			null,
			true,
			true,
			WebContentMode.DUMMY,
			null,
			5,
			3,
			3,
			null,
			0L,
			0L,
			AssetTagNames.EMPTY);

		assertEquals(WebContentMode.DUMMY, spec.mode());
		assertArrayEquals(new String[0], spec.locales());
		assertEquals("", spec.baseArticle());
		assertEquals("", spec.linkLists());
	}

	@Test
	void defaultsForStructureTemplateMode() {
		WebContentBatchSpec spec = new WebContentBatchSpec(
			new BatchSpec(1, "Struct"),
			new long[] {20L},
			0L,
			new String[] {"en_US"},
			true,
			true,
			WebContentMode.STRUCTURE_TEMPLATE,
			null,
			0,
			0,
			0,
			null,
			300L,
			400L,
			AssetTagNames.EMPTY);

		assertEquals(WebContentMode.STRUCTURE_TEMPLATE, spec.mode());
		assertEquals(300L, spec.ddmStructureId());
		assertEquals(400L, spec.ddmTemplateId());
		assertEquals("", spec.baseArticle());
		assertEquals("", spec.linkLists());
	}

	@Test
	void tags_null_defaults_to_empty() {
		WebContentBatchSpec spec = new WebContentBatchSpec(
			new BatchSpec(1, "WC"),
			new long[] {1L},
			0L,
			new String[] {"en_US"},
			true,
			true,
			WebContentMode.SIMPLE,
			"body",
			5,
			3,
			3,
			"",
			0L,
			0L,
			null);

		assertSame(AssetTagNames.EMPTY, spec.tags());
	}

	private void _assertInvalidLocales(String... locales) {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _builder().locales(locales).build());

		assertEquals(
			"locales entries must be non-blank and unique",
			exception.getMessage());
	}

	private static _Builder _builder() {
		return new _Builder();
	}

	private static class _Builder {

		_Builder baseArticle(String baseArticle) {
			_baseArticle = baseArticle;

			return this;
		}

		_Builder batch(BatchSpec batch) {
			_batch = batch;

			return this;
		}

		WebContentBatchSpec build() {
			return new WebContentBatchSpec(
				_batch, _groupIds, _folderId, _locales, _neverExpire,
				_neverReview, _mode, _baseArticle,
				_titleWords, _totalParagraphs, _randomAmount, _linkLists,
				_ddmStructureId, _ddmTemplateId, AssetTagNames.EMPTY);
		}

		_Builder dummySettings(int words, int paragraphs, int random) {
			_titleWords = words;
			_totalParagraphs = paragraphs;
			_randomAmount = random;

			return this;
		}

		_Builder mode(WebContentMode mode) {
			_mode = mode;

			return this;
		}

		_Builder ids(long structureId, long templateId) {
			_ddmStructureId = structureId;
			_ddmTemplateId = templateId;

			return this;
		}

		_Builder groupIds(long[] groupIds) {
			_groupIds = groupIds;

			return this;
		}

		_Builder linkLists(String linkLists) {
			_linkLists = linkLists;

			return this;
		}

		_Builder locales(String[] locales) {
			_locales = locales;

			return this;
		}

		private String _baseArticle = "<p>hello</p>";
		private BatchSpec _batch = new BatchSpec(5, "Article");
		private long _ddmStructureId = 100L;
		private long _ddmTemplateId = 200L;
		private long _folderId = 42L;
		private long[] _groupIds = {123L};
		private String _linkLists = "http://example.com/img.png";
		private String[] _locales = {"en_US"};
		private WebContentMode _mode = WebContentMode.SIMPLE;
		private boolean _neverExpire = true;
		private boolean _neverReview = false;
		private int _randomAmount = 5;
		private int _titleWords = 7;
		private int _totalParagraphs = 4;

	}

}
