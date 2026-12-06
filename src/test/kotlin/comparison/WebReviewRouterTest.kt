package comparison

import comparison.infrastructure.web.WebReviewRouter
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.*
import kotlin.test.assertEquals
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import services.Messages

class WebReviewRouterTest {

    @Test
    fun `test parseQueryParams with ampersand in path parameter preserves full path`() {
        val originalPath = "C:\\Users\\xiyun\\Music\\Bruno & Marrone\\Sonhos, Amores e Sucessos\\Bruno & Marrone - Por um Minuto (Por un Minuto).flac"
        val encodedParam = URLEncoder.encode(originalPath, StandardCharsets.UTF_8.name())
        val rawQuery = "path=$encodedParam"

        val params = WebReviewRouter.parseQueryParams(rawQuery)

        assertEquals(originalPath, params["path"])
    }

    @Test
    fun `test parseQueryParams with multiple parameters and special characters`() {
        val path = "C:\\Musics\\Cailin Russo & Chrissy Costanza - Phoenix.flac"
        val rawQuery = "id=42&path=" + URLEncoder.encode(path, StandardCharsets.UTF_8.name()) + "&q=" + URLEncoder.encode("Bruno & Marrone", StandardCharsets.UTF_8.name())

        val params = WebReviewRouter.parseQueryParams(rawQuery)

        assertEquals("42", params["id"])
        assertEquals(path, params["path"])
        assertEquals("Bruno & Marrone", params["q"])
    }

    @Test
    fun `test parseQueryParams with null or blank query returns empty map`() {
        assertEquals(WebReviewRouter.parseQueryParams(null), emptyMap())
        assertEquals(WebReviewRouter.parseQueryParams(""), emptyMap())
        assertEquals(WebReviewRouter.parseQueryParams("   "), emptyMap())
    }

    @Test
    fun `test Messages getAll returns non-empty map and changes with locale`() {
        val originalLocale = Messages.getLocale()
        try {
            Messages.setLocale(Locale.ENGLISH)
            val enMessages = Messages.getAll()
            Assertions.assertTrue(enMessages.isNotEmpty(), "English messages should not be empty")
            assertEquals("Operations Dashboard", enMessages["web.menu.hero_title"])

            Messages.setLocale(Locale.forLanguageTag("pt-BR"))
            val ptMessages = Messages.getAll()
            Assertions.assertTrue(ptMessages.isNotEmpty(), "Portuguese messages should not be empty")
            assertEquals("Painel Geral de Operações", ptMessages["web.menu.hero_title"])
        } finally {
            Messages.setLocale(originalLocale)
        }
    }

    @Test
    fun `test key symmetry between English, Portuguese and Spanish bundles`() {
        val originalLocale = Messages.getLocale()
        try {
            Messages.setLocale(Locale.ENGLISH)
            val enKeys = Messages.getAll().keys

            Messages.setLocale(Locale.forLanguageTag("pt-BR"))
            val ptKeys = Messages.getAll().keys

            Messages.setLocale(Locale.forLanguageTag("es"))
            val esKeys = Messages.getAll().keys

            val missingInPt = enKeys - ptKeys
            val missingInEnFromPt = ptKeys - enKeys
            val missingInEs = enKeys - esKeys
            val missingInEnFromEs = esKeys - enKeys

            Assertions.assertTrue(missingInPt.isEmpty(), "Keys in EN but missing in PT: $missingInPt")
            Assertions.assertTrue(missingInEnFromPt.isEmpty(), "Keys in PT but missing in EN: $missingInEnFromPt")
            Assertions.assertTrue(missingInEs.isEmpty(), "Keys in EN but missing in ES: $missingInEs")
            Assertions.assertTrue(missingInEnFromEs.isEmpty(), "Keys in ES but missing in EN: $missingInEnFromEs")
        } finally {
            Messages.setLocale(originalLocale)
        }
    }

    @Test
    fun `test all web keys used in index html are present in messages bundle`() {
        val htmlStream = javaClass.getResourceAsStream("/web/index.html")
        Assertions.assertNotNull(htmlStream, "/web/index.html resource must exist")
        val html = (htmlStream ?: return).bufferedReader().use { it.readText() }

        val tRegex = java.util.regex.Pattern.compile("""t\(\s*['"]([a-zA-Z0-9_.]+)['"]""")
        val dataI18nRegex = java.util.regex.Pattern.compile("""data-i18n(?:-html|-title|-placeholder|-alt)?=["']([a-zA-Z0-9_.]+)["']""")

        val usedKeys = mutableSetOf<String>()
        val tMatcher = tRegex.matcher(html)
        while (tMatcher.find()) {
            usedKeys.add(tMatcher.group(1))
        }
        val dataMatcher = dataI18nRegex.matcher(html)
        while (dataMatcher.find()) {
            usedKeys.add(dataMatcher.group(1))
        }

        val allDefinedKeys = Messages.getAll().keys
        val webKeysUsed = usedKeys.filter { it.startsWith("web.") }
        val missingKeys = webKeysUsed.filterNot { allDefinedKeys.contains(it) }

        Assertions.assertTrue(
            missingKeys.isEmpty(), "All web.* keys in index.html must exist in messages properties, missing: $missingKeys"
        )
    }

    @Test
    fun `test all 10 menu options have non-empty titles and hints across EN, PT-BR and ES`() {
        val originalLocale = Messages.getLocale()
        try {
            for (locale in listOf(Locale.ENGLISH, Locale.forLanguageTag("pt-BR"), Locale.forLanguageTag("es"))) {
                Messages.setLocale(locale)
                for (i in 0..9) {
                    val title = Messages.get("menu.option.$i.title")
                    val hint = Messages.get("menu.option.$i.hint")
                    Assertions.assertTrue(title.isNotBlank(), "Title for menu option $i in $locale should not be blank")
                    Assertions.assertTrue(hint.isNotBlank(), "Hint for menu option $i in $locale should not be blank")
                    Assertions.assertFalse(title.startsWith("!"), "Title for menu option $i in $locale missing translation: $title")
                    Assertions.assertFalse(hint.startsWith("!"), "Hint for menu option $i in $locale missing translation: $hint")
                }
            }
        } finally {
            Messages.setLocale(originalLocale)
        }
    }

    @Test
    fun `test index html contains no corrupted replacement tokens`() {
        val htmlStream = javaClass.getResourceAsStream("/web/index.html")
        Assertions.assertNotNull(htmlStream, "/web/index.html resource must exist")
        val html = (htmlStream ?: return).bufferedReader().use { it.readText() }

        Assertions.assertFalse(html.contains("[\\n"), "index.html should not contain broken '[\\\\n' string")
        Assertions.assertFalse(html.contains(",\\n"), "index.html should not contain broken ',\\\\n' string")
        Assertions.assertFalse(html.contains(")\\n"), "index.html should not contain broken ')\\\\n' string")
    }

    @Test
    fun `test shutdown endpoint triggers onShutdownRequested after grace period when last tab closes`() {
        val shutdownLatch = java.util.concurrent.CountDownLatch(1)
        val router = createTestRouter(graceMs = 80L) {
            shutdownLatch.countDown()
        }
        val server = comparison.infrastructure.web.WebLyricReviewServerImpl(router)
        val port = server.start(0)
        try {
            sendHttpPost("http://localhost:$port/api/heartbeat?clientId=tab-1")
            sendHttpPost("http://localhost:$port/api/shutdown?clientId=tab-1")

            Assertions.assertTrue(
                shutdownLatch.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS),
                "Server should trigger shutdown callback when the last client closes"
            )
        } finally {
            server.stop()
        }
    }

    @Test
    fun `test shutdown is cancelled if page reloads and sends heartbeat within grace period`() {
        val shutdownCalled = java.util.concurrent.atomic.AtomicBoolean(false)
        val router = createTestRouter(graceMs = 200L) {
            shutdownCalled.set(true)
        }
        val server = comparison.infrastructure.web.WebLyricReviewServerImpl(router)
        val port = server.start(0)
        try {
            sendHttpPost("http://localhost:$port/api/heartbeat?clientId=tab-old")
            sendHttpPost("http://localhost:$port/api/shutdown?clientId=tab-old")
            // Simulate immediate page reload (new tab clientId)
            Thread.sleep(30)
            sendHttpPost("http://localhost:$port/api/heartbeat?clientId=tab-new")

            Thread.sleep(300)
            Assertions.assertFalse(
                shutdownCalled.get(),
                "Server must NOT shut down when page reloads within grace period"
            )
        } finally {
            server.stop()
        }
    }

    private fun createTestRouter(graceMs: Long, onShutdown: () -> Unit): WebReviewRouter {
        val reportParser = comparison.infrastructure.parsers.LyricsReportParserImpl()
        val metadataExtractor = comparison.infrastructure.audio.AudioMetadataExtractorImpl()
        val lrcClient = object : comparison.domain.ports.LrcLibClient {
            override fun getLyrics(trackName: String, artistName: String, albumName: String?, durationSeconds: Int?) = null
            override fun searchLyrics(query: String) = emptyList<comparison.domain.models.LrcLibLyrics>()
        }
        val storage = comparison.infrastructure.io.LyricFileStorageImpl()
        val lineParser = comparison.infrastructure.parsers.LyricLineParserImpl()
        val parseLines = comparison.application.usecases.ParseLyricLinesUseCase(lineParser)
        val fetchLrc = comparison.application.usecases.FetchLrcLibLyricsUseCase(lrcClient)
        return WebReviewRouter(
            parseReportUseCase = comparison.application.usecases.ParseIssuesReportUseCase(reportParser),
            extractDetailsUseCase = comparison.application.usecases.ExtractTrackDetailsUseCase(
                metadataExtractor, storage, parseLines, fetchLrc
            ),
            saveLyricUseCase = comparison.application.usecases.SaveLyricChoiceUseCase(storage),
            fetchLrcLibUseCase = fetchLrc,
            audioMetadataExtractor = metadataExtractor,
            shutdownGracePeriodMs = graceMs,
            onShutdownRequested = onShutdown
        )
    }

    private fun sendHttpPost(urlStr: String): Int {
        val conn = (java.net.URI.create(urlStr).toURL().openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 2000
            readTimeout = 2000
        }
        conn.outputStream.use { it.write(ByteArray(0)) }
        val code = conn.responseCode
        conn.disconnect()
        return code
    }

    @Test
    fun `test clean-embedded-lyrics endpoint removes embedded synced lyrics from flac file`(
        @org.junit.jupiter.api.io.TempDir tempDir: java.io.File
    ) {
        val flac = services.EmbeddedLyricsHelperTest.createMinimalFlac(
            java.io.File(tempDir, "Roberto Carlos - Detalhes.flac")
        )
        val audioObj = org.jaudiotagger.audio.AudioFileIO.read(flac)
        audioObj.tagOrCreateAndSetDefault.setField(
            org.jaudiotagger.tag.FieldKey.LYRICS,
            "[00:12.72] Não adianta nem tentar\n[00:17.61] Me esquecer"
        )
        audioObj.commit()

        val router = createTestRouter(graceMs = 5000L) {}
        val server = comparison.infrastructure.web.WebLyricReviewServerImpl(router)
        val port = server.start(0)
        try {
            val conn = (java.net.URI.create("http://localhost:$port/api/clean-embedded-lyrics").toURL()
                .openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = com.google.gson.Gson().toJson(mapOf("audioPath" to flac.absolutePath))
            conn.outputStream.use { it.write(payload.toByteArray(StandardCharsets.UTF_8)) }

            assertEquals(200, conn.responseCode)
            val body = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            conn.disconnect()

            Assertions.assertTrue(body.contains("\"modified\":true"), "Expected modified:true, got: $body")
            Assertions.assertTrue(body.contains("LYRICS"), "Expected LYRICS in removedTags, got: $body")
            Assertions.assertNull(services.EmbeddedLyricsHelper.inspectEmbeddedSyncedLyrics(flac))
        } finally {
            server.stop()
        }
    }

    @Test
    fun `test runtime locale API switches languages dynamically and logs endpoints serve structured events and files`() {
        val originalLocale = Messages.getLocale()
        services.LoggingInitializer.init()
        services.AuditLogServiceImpl().logSkipped(
            operation = "Router Test",
            targetFile = java.io.File("RouterTrack.opus"),
            reasonKey = "audit.reason.unsupported_tag_format",
            reasonArgs = listOf("opus")
        )

        val router = createTestRouter(graceMs = 5000L) {}
        val server = comparison.infrastructure.web.WebLyricReviewServerImpl(router)
        val port = server.start(0)
        val gson = com.google.gson.Gson()
        try {
            // 1. GET /api/locale
            val getConn = (java.net.URI.create("http://localhost:$port/api/locale").toURL()
                .openConnection() as java.net.HttpURLConnection)
            assertEquals(200, getConn.responseCode)
            val getBody = getConn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            getConn.disconnect()
            Assertions.assertTrue(getBody.contains("\"availableLocales\""), "Expected availableLocales in GET /api/locale: $getBody")

            // 2. POST /api/locale -> switch to Spanish
            val postEsConn = (java.net.URI.create("http://localhost:$port/api/locale").toURL()
                .openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            postEsConn.outputStream.use { it.write("""{"locale":"es"}""".toByteArray(StandardCharsets.UTF_8)) }
            assertEquals(200, postEsConn.responseCode)
            val esBody = postEsConn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            postEsConn.disconnect()
            val esMap = gson.fromJson(esBody, Map::class.java)
            assertEquals("es", esMap["locale"])

            // 3. GET /api/logs/events?category=SKIPPED -> renderedMessage should now be in Spanish
            val eventsConn = (java.net.URI.create("http://localhost:$port/api/logs/events?category=SKIPPED&q=RouterTrack.opus").toURL()
                .openConnection() as java.net.HttpURLConnection)
            assertEquals(200, eventsConn.responseCode)
            val eventsBody = eventsConn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            eventsConn.disconnect()
            Assertions.assertTrue(eventsBody.contains("Omitido "), "Expected Spanish renderedMessage in /api/logs/events: $eventsBody")

            // 4. POST /api/locale -> switch to auto (system default)
            val postAutoConn = (java.net.URI.create("http://localhost:$port/api/locale").toURL()
                .openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            postAutoConn.outputStream.use { it.write("""{"locale":"auto"}""".toByteArray(StandardCharsets.UTF_8)) }
            assertEquals(200, postAutoConn.responseCode)
            val autoBody = postAutoConn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            postAutoConn.disconnect()
            Assertions.assertTrue(autoBody.contains("\"isAuto\":true"), "Expected isAuto:true for auto locale: $autoBody")

            // 5. GET /api/logs/files and GET /api/logs/file
            val filesConn = (java.net.URI.create("http://localhost:$port/api/logs/files").toURL()
                .openConnection() as java.net.HttpURLConnection)
            assertEquals(200, filesConn.responseCode)
            val filesBody = filesConn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            filesConn.disconnect()
            Assertions.assertTrue(filesBody.contains("flac_lyric_events.jsonl"), "Expected events jsonl in /api/logs/files: $filesBody")

            val fileConn = (java.net.URI.create("http://localhost:$port/api/logs/file?name=flac_lyric_events.jsonl&tail=20").toURL()
                .openConnection() as java.net.HttpURLConnection)
            assertEquals(200, fileConn.responseCode)
            val fileBody = fileConn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            fileConn.disconnect()
            Assertions.assertTrue(fileBody.contains("RouterTrack.opus"), "Expected RouterTrack.opus in tail of jsonl: $fileBody")

            // 6. Traversal attempt should return 404
            val badConn = (java.net.URI.create("http://localhost:$port/api/logs/file?name=../build.gradle.kts").toURL()
                .openConnection() as java.net.HttpURLConnection)
            assertEquals(404, badConn.responseCode)
            badConn.disconnect()
        } finally {
            server.stop()
            Messages.setLocale(originalLocale)
        }
    }

    @Test
    fun `test library tracks endpoint lists all songs regardless of lyric presence and supports track inspection and saving`(
        @org.junit.jupiter.api.io.TempDir tempDir: java.io.File
    ) {
        val albumDir = java.io.File(tempDir, "Coldplay/Parachutes").apply { mkdirs() }
        val flacWithLrc = services.EmbeddedLyricsHelperTest.createMinimalFlac(
            java.io.File(albumDir, "Coldplay - Shiver.flac")
        )
        val existingLrc = java.io.File(albumDir, "Coldplay - Shiver.lrc").apply {
            writeText("[00:10.00] So I look in your direction", StandardCharsets.UTF_8)
        }
        val flacWithoutLrc = services.EmbeddedLyricsHelperTest.createMinimalFlac(
            java.io.File(albumDir, "Coldplay - Yellow.flac")
        )
        val expectedNewLrc = java.io.File(albumDir, "Coldplay - Yellow.lrc")

        val router = createTestRouter(graceMs = 5000L) {}
        val server = comparison.infrastructure.web.WebLyricReviewServerImpl(router)
        val port = server.start(0)
        val gson = com.google.gson.Gson()
        try {
            // 1. Missing/invalid directory returns 400
            val invalidConn = (java.net.URI.create("http://localhost:$port/api/library/tracks?dir=" + URLEncoder.encode(java.io.File(tempDir, "missing").absolutePath, StandardCharsets.UTF_8.name())).toURL()
                .openConnection() as java.net.HttpURLConnection)
            assertEquals(400, invalidConn.responseCode)
            invalidConn.disconnect()

            // 2. Valid directory returns BOTH tracks (with and without .lrc)
            val encodedDir = URLEncoder.encode(tempDir.absolutePath, StandardCharsets.UTF_8.name())
            val listConn = (java.net.URI.create("http://localhost:$port/api/library/tracks?dir=$encodedDir").toURL()
                .openConnection() as java.net.HttpURLConnection)
            assertEquals(200, listConn.responseCode)
            val listBody = listConn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            listConn.disconnect()

            val listJson = gson.fromJson(listBody, Map::class.java)
            assertEquals(2.0, listJson["totalTracks"])
            assertEquals(1.0, listJson["withLyricsCount"])
            assertEquals(1.0, listJson["withoutLyricsCount"])

            @Suppress("UNCHECKED_CAST")
            val items = listJson["items"] as List<Map<String, Any?>>
            assertEquals(2, items.size)
            assertEquals(flacWithLrc.name, items[0]["fileName"])
            assertEquals(true, items[0]["hasLyric"])
            assertEquals(flacWithoutLrc.name, items[1]["fileName"])
            assertEquals(false, items[1]["hasLyric"])

            // 3. Inspect track WITH existing .lrc -> local lyrics loaded
            val track1Conn = (java.net.URI.create("http://localhost:$port/api/track?id=1").toURL()
                .openConnection() as java.net.HttpURLConnection)
            assertEquals(200, track1Conn.responseCode)
            val track1Body = track1Conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            track1Conn.disconnect()
            Assertions.assertTrue(track1Body.contains("So I look in your direction"), "Expected existing local lyric in /api/track?id=1: $track1Body")

            // 4. Inspect track WITHOUT .lrc -> empty local lines, ready for search/edit/save
            val track2Conn = (java.net.URI.create("http://localhost:$port/api/track?id=2").toURL()
                .openConnection() as java.net.HttpURLConnection)
            assertEquals(200, track2Conn.responseCode)
            val track2Body = track2Conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            track2Conn.disconnect()
            Assertions.assertTrue(track2Body.contains("\"localLines\":[]"), "Expected empty localLines for song without .lrc: $track2Body")

            // 5. Save edited lyric for song WITH existing .lrc
            val saveExistingConn = (java.net.URI.create("http://localhost:$port/api/save").toURL()
                .openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val editPayload = gson.toJson(
                mapOf(
                    "lyricPath" to existingLrc.absolutePath,
                    "choice" to "LOCAL",
                    "customLrcContent" to "[00:10.00] Edited verse line"
                )
            )
            saveExistingConn.outputStream.use { it.write(editPayload.toByteArray(StandardCharsets.UTF_8)) }
            assertEquals(200, saveExistingConn.responseCode)
            saveExistingConn.disconnect()
            assertEquals("[00:10.00] Edited verse line", existingLrc.readText(StandardCharsets.UTF_8))

            // 6. Save new lyric for song WITHOUT .lrc
            val saveNewConn = (java.net.URI.create("http://localhost:$port/api/save").toURL()
                .openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val newPayload = gson.toJson(
                mapOf(
                    "lyricPath" to expectedNewLrc.absolutePath,
                    "choice" to "LRCLIB",
                    "customLrcContent" to "[00:35.00] Look at the stars"
                )
            )
            saveNewConn.outputStream.use { it.write(newPayload.toByteArray(StandardCharsets.UTF_8)) }
            assertEquals(200, saveNewConn.responseCode)
            saveNewConn.disconnect()
            Assertions.assertTrue(expectedNewLrc.exists(), "Expected new .lrc file to be created")
            assertEquals("[00:35.00] Look at the stars", expectedNewLrc.readText(StandardCharsets.UTF_8))
        } finally {
            server.stop()
        }
    }
}
