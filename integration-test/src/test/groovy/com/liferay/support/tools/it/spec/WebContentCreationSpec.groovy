package com.liferay.support.tools.it.spec

import com.liferay.support.tools.it.util.JsonwsSetupHelper
import com.liferay.support.tools.it.util.LdfResourceClient

import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.xpath.XPathConstants
import javax.xml.xpath.XPathFactory

import spock.lang.Shared

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import org.xml.sax.InputSource

class WebContentCreationSpec extends BaseLiferaySpec {

	private static final Logger log = LoggerFactory.getLogger(
		WebContentCreationSpec)

	@Shared
	LdfResourceClient ldf

	@Shared
	JsonwsSetupHelper jsonws

	def setupSpec() {
		ensureBundleActive()

		ldf = new LdfResourceClient(liferay.baseUrl)

		// Log in the admin session so JsonwsSetupHelper (which uses Basic Auth against
		// JSONWS) runs under an already-primed cookie store. D2 removed the
		// password-change detour; this is now a one-shot login.
		ldf.login()

		jsonws = new JsonwsSetupHelper(liferay.baseUrl)
	}

	def cleanupSpec() {
		jsonws?.cleanupAll()
		ldf?.close()
	}

	def 'creates articles with simple content type in a single site'() {
		given:
		Map site = jsonws.createSite(
			"WcmSimpleSingle-${System.nanoTime()}")
		Long siteId = site.groupId as Long

		when:
		Map response = ldf.createWebContent([
			count: 3,
			baseName: 'Hello',
			groupIds: [siteId],
			createContentsType: '0',
			baseArticle: 'Sample body text',
			folderId: 0
		])

		then:
		response.ok == true
		response.totalCreated == 3

		and:
		int articleCount = jsonwsGet(
			"journal.journalarticle/get-articles-count" +
			"/group-id/${siteId}/folder-id/0") as int

		articleCount == 3
	}

	def 'stores the same title and description for both requested locales'() {
		given:
		Map site = jsonws.createSite("WcmLocalized-${System.nanoTime()}")
		Long siteId = site.groupId as Long
		String baseName = 'Localized'
		String expectedTitle = "${baseName} 1"

		when:
		Map response = ldf.createWebContent([
			count: 1,
			baseName: baseName,
			groupIds: [siteId],
			createContentsType: '0',
			baseArticle: 'Sample body text',
			folderId: 0,
			locales: 'ja_JP,en_US'
		])

		then:
		assert response.error == null : "${response}"
		assert response.ok == true : "${response}"
		response.totalRequested == 1
		response.totalCreated == 1
		response.perSite.size() == 1
		(response.perSite[0].groupId as Long) == siteId
		response.perSite[0].created == 1
		response.perSite[0].failed == 0

		when:
		List articles = jsonwsGet(
			"journal.journalarticle/get-articles" +
			"/group-id/${siteId}/folder-id/0/locale/en_US") as List

		then:
		assert articles?.size() == 1 : "${articles}"
		Map article = articles.first() as Map
		Element titleRoot = _parseRoot(article.titleMapAsXML as String)
		Map<String, String> titles = _localizedValues(titleRoot, 'Title')
		assert titles['ja_JP'] == expectedTitle : "${article}"
		(article.groupId as Long) == siteId
		(article.folderId as Long) == 0L

		and:
		Element descriptionRoot = _parseRoot(
			article.descriptionMapAsXML as String)

		titleRoot.getAttribute('default-locale') == 'ja_JP'
		descriptionRoot.getAttribute('default-locale') == 'ja_JP'
		titles == [ja_JP: expectedTitle, en_US: expectedTitle]
		_localizedValues(descriptionRoot, 'Description') == [
			ja_JP: baseName, en_US: baseName]
	}

	def 'creates articles in multiple sites and reports per-site success'() {
		given:
		Map siteA = jsonws.createSite(
			"WcmMultiA-${System.nanoTime()}")
		Map siteB = jsonws.createSite(
			"WcmMultiB-${System.nanoTime()}")

		Long siteAId = siteA.groupId as Long
		Long siteBId = siteB.groupId as Long

		when:
		Map response = ldf.createWebContent([
			count: 5,
			baseName: 'MultiSite',
			groupIds: [siteAId, siteBId],
			createContentsType: '0',
			baseArticle: 'Sample body',
			folderId: 0
		])

		then: 'response reports totals and per-site success'
		response.ok == true
		response.totalRequested == 10
		response.totalCreated == 10

		and: 'perSite list has two entries, each with created=5, failed=0'
		List perSite = response.perSite as List
		perSite.size() == 2

		Map entryA = perSite.find { (it.groupId as Long) == siteAId } as Map
		Map entryB = perSite.find { (it.groupId as Long) == siteBId } as Map

		entryA != null
		(entryA.created as int) == 5
		(entryA.failed as int) == 0

		entryB != null
		(entryB.created as int) == 5
		(entryB.failed as int) == 0

		and: 'JSONWS confirms 5 articles in each site'
		int countA = jsonwsGet(
			"journal.journalarticle/get-articles-count" +
			"/group-id/${siteAId}/folder-id/0") as int
		int countB = jsonwsGet(
			"journal.journalarticle/get-articles-count" +
			"/group-id/${siteBId}/folder-id/0") as int

		countA == 5
		countB == 5
	}

	def 'creates articles with random content generator'() {
		given:
		Map site = jsonws.createSite(
			"WcmRandom-${System.nanoTime()}")
		Long siteId = site.groupId as Long

		when:
		Map response = ldf.createWebContent([
			count: 2,
			baseName: 'Random',
			groupIds: [siteId],
			createContentsType: '1',
			titleWords: 5,
			totalParagraphs: 3,
			randomAmount: 0,
			linkLists: '',
			folderId: 0
		])

		then: 'response reports both articles created'
		response.ok == true
		response.totalCreated == 2

		and: 'JSONWS reports 2 articles in the site'
		int articleCount = jsonwsGet(
			"journal.journalarticle/get-articles-count" +
			"/group-id/${siteId}/folder-id/0") as int

		articleCount == 2

		and: 'each article content carries at least 3 paragraph lines'
		List articles = jsonwsGet(
			"journal.journalarticle/get-articles" +
			"/group-id/${siteId}/folder-id/0/locale/en_US") as List

		articles.size() == 2

		articles.every { article ->
			String content = (article.content as String) ?: ''

			log.info(
				'Random article {} content length={}', article.articleId,
				content.length())

			int paragraphLines = _countParagraphLines(content)

			paragraphLines >= 3
		}
	}

	def 'stores required text, numeric, date and select values for every article'() {
		given:
		Map request = _structureRequest([
			Heading: 'text', Quantity: 'numeric', Published: 'date', Topic: 'select'
		])

		when:
		Map response = ldf.createWebContent(request)

		then:
		_assertCreated(response, request)
		_assertArticles(request) { title ->
			[Heading: title, Quantity: '1', Published: '1970-01-01', Topic: ['Zulu']]
		}

		cleanup:
		_deleteArticles(request)
	}

	def 'stores rich text, checkbox, radio, multiple choice, color and nested text'() {
		given:
		Map request = _structureRequest([
			Body: 'rich_text', Enabled: 'checkbox', Priority: 'radio',
			Tags: 'checkbox_multiple', Accent: 'color', Section: [Caption: 'text']
		])

		when:
		Map response = ldf.createWebContent(request)

		then:
		_assertCreated(response, request)
		_assertArticles(request) { title ->
			[Body: "<p>${title}</p>".toString(), Enabled: 'false', Priority: 'Zulu',
				Tags: '["Zulu"]', Accent: '#000000', 'Section/Caption': title]
		}

		cleanup:
		_deleteArticles(request)
	}

	def 'rejects a required image without creating any articles'() {
		given:
		Map request = _structureRequest([Photo: 'image'])

		when:
		Map response = ldf.createWebContent(request)

		then:
		assert response.success == false : "${response}"
		response.error == "ddmStructureId ${request.ddmStructureId} has a required field " +
			"'Photo' of type 'image' that cannot be generated"
		_articles(request) == []

		cleanup:
		_deleteArticles(request)
	}

	def 'rejects a missing structure id before creating in any site'() {
		// CompanyScopedIds validates ddmStructureId before the first site's
		// transaction, so the whole batch is rejected as invalid input.
		given:
		Map siteA = jsonws.createSite(
			"WcmStructA-${System.nanoTime()}")
		Map siteB = jsonws.createSite(
			"WcmStructB-${System.nanoTime()}")

		Long siteAId = siteA.groupId as Long
		Long siteBId = siteB.groupId as Long

		when:
		Map response = ldf.createWebContent([
			count: 3,
			baseName: 'Struct',
			groupIds: [siteAId, siteBId],
			createContentsType: '2',
			ddmStructureId: 999_999_999,
			ddmTemplateId: 999_999_999,
			folderId: 0
		])

		then: 'the batch is rejected with the missing-structure error'
		assert response.success == false : "${response}"
		assert (response.error as String)?.contains(
			'ddmStructureId 999999999 does not exist') : "${response}"

		and: 'JSONWS shows both sites have zero articles'
		int countA = jsonwsGet(
			"journal.journalarticle/get-articles-count" +
			"/group-id/${siteAId}/folder-id/0") as int
		int countB = jsonwsGet(
			"journal.journalarticle/get-articles-count" +
			"/group-id/${siteBId}/folder-id/0") as int

		countA == 0
		countB == 0
	}

	def 'reports per-site failure when the article title is too long'() {
		// The article title fails inside each site transaction.
		given:
		Map siteA = jsonws.createSite(
			"WcmLongTitleA-${System.nanoTime()}")
		Map siteB = jsonws.createSite(
			"WcmLongTitleB-${System.nanoTime()}")

		Long siteAId = siteA.groupId as Long
		Long siteBId = siteB.groupId as Long

		when:
		Map response = ldf.createWebContent([
			count: 3,
			baseName: 'x' * 900,
			groupIds: [siteAId, siteBId],
			createContentsType: '0',
			baseArticle: 'Sample body',
			folderId: 0
		])

		then: 'overall response is not ok and nothing was created'
		response.ok == false
		response.totalRequested == 6
		response.totalCreated == 0

		and: 'JSONWS shows both sites have zero articles'
		int countA = jsonwsGet(
			"journal.journalarticle/get-articles-count" +
			"/group-id/${siteAId}/folder-id/0") as int
		int countB = jsonwsGet(
			"journal.journalarticle/get-articles-count" +
			"/group-id/${siteBId}/folder-id/0") as int

		countA == 0
		countB == 0

		and: 'perSite payload reports a non-empty error for each site'
		List perSite = response.perSite as List
		perSite.size() == 2

		Map entryA = perSite.find { (it.groupId as Long) == siteAId } as Map
		Map entryB = perSite.find { (it.groupId as Long) == siteBId } as Map

		entryA != null
		(entryA.failed as int) == 3
		(entryA.error as String)?.trim()

		entryB != null
		(entryB.failed as int) == 3
		(entryB.error as String)?.trim()
	}

	private Map _structureRequest(Map fields) {
		long siteId = jsonws.createSite("WcmFields-${System.nanoTime()}").groupId as long
		long structureId = jsonws.createJournalStructure(siteId, fields)

		return [
			count: 2, baseName: 'Structured', groupIds: [siteId], folderId: 0,
			locales: 'en_US', createContentsType: '2', ddmStructureId: structureId,
			ddmTemplateId: jsonws.createJournalTemplate(siteId, structureId)
		]
	}

	private static void _assertCreated(Map response, Map request) {
		assert response.error == null : "creator failed: ${response}"
		assert response.ok == true
		assert response.totalRequested == request.count
		assert response.totalCreated == request.count
		assert response.perSite.size() == 1
		assert (response.perSite[0].groupId as long) == request.groupIds[0]
		assert response.perSite[0].created == request.count
		assert response.perSite[0].failed == 0
	}

	private List _articles(Map request) {
		return jsonwsGet(
			"journal.journalarticle/get-articles" +
			"/group-id/${request.groupIds[0]}/folder-id/0/locale/en_US") as List
	}

	private void _assertArticles(Map request, Closure expectedValues) {
		List articles = _articles(request)

		assert articles.size() == request.count
		assert articles.every { (it.groupId as long) == request.groupIds[0] }
		assert articles*.title.sort() == ['Structured 1', 'Structured 2']

		def factory = DocumentBuilderFactory.newInstance()
		factory.setFeature('http://apache.org/xml/features/disallow-doctype-decl', true)
		factory.setCoalescing(true)
		def builder = factory.newDocumentBuilder()
		def xpath = XPathFactory.newInstance().newXPath()

		articles.each { article ->
			def xml = builder.parse(new InputSource(new StringReader(article.content)))
			Map expected = expectedValues(article.title)

			assert xpath.evaluate(
				'count(//dynamic-content)', xml, XPathConstants.NUMBER) == expected.size()

			expected.each { path, value ->
				String elements = path.split('/').collect { name ->
					"dynamic-element[@name='${name}']"
				}.join('/')
				String content = "/root/${elements}/dynamic-content[@language-id='en_US']"

				// Select stores options as elements. Radio and checkbox_multiple
				// have direct text alongside a separate option-reference element.
				if (value instanceof List) {
					def options = xpath.evaluate(
						"${content}/option", xml, XPathConstants.NODESET)

					assert (0..<options.length).collect { options.item(it).textContent } == value
				}
				else {
					def text = xpath.evaluate(
						"${content}/text()[normalize-space()]", xml, XPathConstants.NODESET)

					assert text.length == 1 : "${path} in ${article.content}"
					assert text.item(0).textContent.trim() == value : "${path} in ${article.title}"
				}
			}
		}
	}

	private void _deleteArticles(Map request) {
		if (request) {
			_articles(request).each { article ->
				assert (article.groupId as long) == request.groupIds[0]
				assert article.articleId
				jsonwsPost('journal.journalarticle/delete-article', [
					groupId: request.groupIds[0], articleId: article.articleId,
					articleURL: '', serviceContext: '{}'
				])
			}
		}
	}

	private static int _countParagraphLines(String content) {
		if ((content == null) || content.isEmpty()) {
			return 0
		}

		int count = 0

		for (String line : content.split('\n')) {
			if ((line != null) && !line.trim().isEmpty()) {
				count++
			}
		}

		return count
	}

	private static Map<String, String> _localizedValues(
		Element root, String tagName) {

		NodeList elements = root.getElementsByTagName(tagName)
		Map<String, String> values = [:]

		for (int i = 0; i < elements.getLength(); i++) {
			Element element = elements.item(i) as Element

			values[element.getAttribute('language-id')] = element.getTextContent()
		}

		return values
	}

	private static Element _parseRoot(String xml) {
		DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance()
		factory.setFeature(
			'http://apache.org/xml/features/disallow-doctype-decl', true)

		return factory.newDocumentBuilder().parse(
			new InputSource(new StringReader(xml))).getDocumentElement()
	}

}
