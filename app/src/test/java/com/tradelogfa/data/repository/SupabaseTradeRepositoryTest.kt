package com.tradelogfa.data.repository

import com.tradelogfa.app.account.OnlineJournalReadStatus
import com.tradelogfa.data.local.StagedTradeImage
import com.tradelogfa.data.local.TradeImageStager
import com.tradelogfa.data.remote.SupabaseTradeSession
import com.tradelogfa.data.remote.createSupabaseTradeClient
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import com.tradelogfa.domain.repository.OnlineTradeProblem
import com.tradelogfa.domain.repository.TradeImageSource
import com.tradelogfa.domain.repository.TradeImageWriteException
import com.tradelogfa.domain.scoring.TradeScoreCalculator
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.encodedPath
import io.ktor.http.headersOf
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseTradeRepositoryTest {
    @get:Rule
    val files = TemporaryFolder()

    @Test
    fun `CRUD uses the verified owner and updates an already collected day`() = runTest {
        val currentRow = AtomicReference<JsonObject?>(null)
        val trade = CompletedTrade(
            journalDate = DAY,
            finalResult = TradeFinalResult.takeProfit(2),
            details = TradeDetails(
                symbol = "EURUSD",
                direction = TradeDirection.BUY,
                timeframeMinutes = 5,
                session = TradeSession.ASIA,
                setups = setOf(TradeSetup.MTR, TradeSetup.BREAKEVEN),
                marketConditions = "Range",
                entryReason = "Retest",
                mistakes = "Early entry",
                strengths = "Good sizing",
                lesson = "Wait",
                description = "Review",
            ),
        )
        withRepository(handler = { request ->
            assertEquals(TABLE_PATH, request.url.encodedPath)
            assertEquals("Bearer account-access-token", request.headers[HttpHeaders.Authorization])
            when (request.method) {
                HttpMethod.Get -> {
                    assertOwnedQuery(request)
                    val idFilter = request.url.parameters["id"]
                    if (idFilter?.startsWith("gt.") == true) {
                        assertEquals("eq.${DAY.value.toEpochDay()}", request.url.parameters["journal_date_epoch_day"])
                    }
                    respondRows(currentRow.get()?.takeUnless { idFilter == "gt.42" })
                }

                HttpMethod.Post -> {
                    val values = request.jsonBody().jsonArray.single().jsonObject
                    assertFalse(values.containsKey("id") || values.containsKey("user_id"))
                    assertTrue(request.headers.getAll("Prefer").orEmpty().joinToString().contains("missing=default"))
                    assertEquals(DAY.value.toEpochDay().toString(), values.getValue("journal_date_epoch_day").jsonPrimitive.content)
                    assertEquals("TP", values.getValue("result_type").jsonPrimitive.content)
                    assertEquals("BREAKEVEN,MTR", values.getValue("setups").jsonPrimitive.content)
                    currentRow.set(JsonObject(values + identity(42)))
                    respondRows(identity(42))
                }

                HttpMethod.Patch -> {
                    assertOwnedQuery(request, "eq.42")
                    val values = request.jsonBody().jsonObject
                    assertFalse(values.keys.any { it in setOf("id", "user_id", "journal_date_epoch_day") })
                    assertEquals(JsonNull, values["result_level"])
                    assertEquals(JsonNull, values["description"])
                    currentRow.set(JsonObject(checkNotNull(currentRow.get()) + values))
                    respondRows(identity(42))
                }

                HttpMethod.Delete -> {
                    assertOwnedQuery(request, "eq.42")
                    respondRows(if (currentRow.getAndSet(null) == null) null else identity(42))
                }

                else -> error("Unexpected trade request: ${request.method}")
            }
        }) { repository, _ ->
            val days = repository.observeTrades(DAY).produceIn(backgroundScope)
            assertEquals(emptyList<SavedTrade>(), days.receive())
            val id = repository.createTrade(trade)
            val saved = SavedTrade(TradeId(42), trade)
            assertEquals(saved.id, id)
            assertEquals(listOf(saved), days.receive())
            assertEquals(saved, repository.getTrade(id))

            val edited = saved.copy(trade = trade.copy(
                finalResult = TradeFinalResult.manualClose(),
                details = trade.details.copy(description = null),
            ))
            repository.updateTrade(edited)
            assertEquals(listOf(edited), days.receive())
            repository.deleteTrade(id)
            assertEquals(emptyList<SavedTrade>(), days.receive())
            assertNull(repository.getTrade(id))
            assertTrue(runCatching { repository.deleteTrade(id) }.exceptionOrNull() is IllegalStateException)
            days.cancel()
        }
    }

    @Test
    fun `calendar sends both month bounds and dashboard loads all pages in journal order`() = runTest {
        val start = GregorianJournalDate.of(2024, 2, 1)
        val nextMonth = GregorianJournalDate.of(2024, 3, 1)
        val rows = listOf(
            row(1, DAY, "TP", 3),
            row(2, start, "SL", 2),
            row(3, DAY, "BE", null),
            row(4, nextMonth, "TP", 4),
        )
        withRepository(handler = { request ->
            assertOwnedQuery(request)
            assertEquals("id.asc.nullslast", request.url.parameters["order"])
            val bound = request.url.parameters["and"]
            if (bound != null) {
                assertEquals(
                    "(journal_date_epoch_day.gte.${start.value.toEpochDay()},journal_date_epoch_day.lt.${nextMonth.value.toEpochDay()})",
                    bound,
                )
            }
            val lastId = checkNotNull(request.url.parameters["id"]).removePrefix("gt.").toInt()
            val matchingRows = if (bound != null) rows.dropLast(1) else rows
            // Emulate a server whose row cap is smaller than the requested limit.
            respondRows(matchingRows.getOrNull(lastId))
        }) { repository, _ ->
            val month = YearMonth.of(2024, 2)
            val calendar = repository.observeTrades(month).first()
            assertEquals(listOf(2L, 1L, 3L), calendar.map { it.id.value })
            assertEquals(1L, TradeScoreCalculator.monthlyScore(calendar.map { it.trade }, month))

            val dashboard = repository.observeTrades().first()
            assertEquals(listOf(4L, 1L, 3L, 2L), dashboard.map { it.id.value })
            assertEquals(3L, TradeScoreCalculator.dailyScore(dashboard.map { it.trade }, DAY))
        }
    }

    @Test
    fun `account switch between precheck and request authorization blocks insert`() = runTest {
        val checks = AtomicInteger(0)
        val requests = AtomicInteger(0)
        withRepository(
            currentUser = { if (checks.getAndIncrement() == 0) verifiedSession() else verifiedSession(OTHER_OWNER) },
            handler = {
                requests.incrementAndGet()
                respondRows(identity(42, OTHER_OWNER))
            },
        ) { repository, _ ->
            val result = runCatching { repository.createTrade(CompletedTrade(DAY, TradeFinalResult.breakEven())) }
            assertTrue(result.exceptionOrNull() is IllegalStateException)
            assertEquals(0, requests.get())
        }
    }

    @Test
    fun `repository rejects foreign rows and updates with no affected row`() = runTest {
        withRepository(handler = { request ->
            when (request.url.parameters["id"]) {
                "eq.5" -> respondRows(row(5, DAY, "BE", null, OTHER_OWNER))
                "eq.42" -> if (request.method == HttpMethod.Patch) respondRows(null) else respondRows(row(42, DAY, "BE", null))
                else -> error("Unexpected row query")
            }
        }) { repository, session ->
            assertTrue(runCatching { repository.getTrade(TradeId(5)) }.exceptionOrNull() is IllegalStateException)
            val trade = SavedTrade(TradeId(42), CompletedTrade(DAY, TradeFinalResult.breakEven()))
            assertTrue(runCatching { repository.updateTrade(trade) }.exceptionOrNull() is IllegalStateException)
            session.close()
            assertTrue(runCatching { repository.getTrade(TradeId(42)) }.exceptionOrNull() is IllegalStateException)
        }
    }

    @Test
    fun `image retrieval requires a link on an owned trade and uses a private path`() = runTest {
        val image = TradeImageId("cccccccc-cccc-4ccc-8ccc-cccccccccccc")
        val other = TradeImageId("dddddddd-dddd-4ddd-8ddd-dddddddddddd")
        val downloadCount = AtomicInteger(0)
        withRepository(handler = { request ->
            if (request.url.encodedPath == TABLE_PATH) {
                assertOwnedQuery(request, "eq.42")
                respondRows(JsonObject(row(42, DAY, "BE", null) + ("image_ids" to JsonPrimitive(image.value))))
            } else {
                assertEquals("/storage/v1/object/authenticated/trade-images/$OWNER/42/${image.value}", request.url.encodedPath)
                assertEquals("Bearer account-access-token", request.headers[HttpHeaders.Authorization])
                downloadCount.incrementAndGet()
                respond("test-image", headers = headersOf(HttpHeaders.ContentType, "image/png"))
            }
        }) { repository, _ ->
            assertNull(repository.readTradeImage(TradeId(42), other) { error("Image was not linked") })
            val content = repository.readTradeImage(TradeId(42), image) { source ->
                source.open().use { it.readBytes().decodeToString() }
            }
            assertEquals("test-image", content)
            assertEquals(1, downloadCount.get())
        }
    }

    @Test
    fun `photo is uploaded before publishing and another device can read and remove it`() = runTest {
        val staged = stagedImage(IMAGE, "photo bytes")
        val record = AtomicReference<JsonObject?>()
        val cloudImage = AtomicReference<String?>()
        val path = "$OWNER/42/${IMAGE.value}"
        val handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { request ->
            assertEquals("Bearer account-access-token", request.headers[HttpHeaders.Authorization])
            when (request.url.encodedPath) {
                "/rest/v1/rpc/begin_trade_image_upload" -> {
                    val body = request.jsonBody().jsonObject
                    assertEquals(JsonNull, body["p_trade_id"])
                    assertEquals(JsonArray(listOf(JsonPrimitive(IMAGE.value))), body["p_image_ids"])
                    respondRows(uploadReservation())
                }
                "/storage/v1/object/trade-images/$path" -> {
                    assertNull(record.get())
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("false", request.headers["x-upsert"])
                    assertEquals("image/png", request.body.contentType.toString())
                    cloudImage.set(request.body.toByteArray().decodeToString())
                    respondJson("""{"Id":"photo-file","Key":"trade-images/$path"}""")
                }
                "/rest/v1/rpc/publish_trade_image_upload" -> {
                    assertEquals("photo bytes", cloudImage.get())
                    val body = request.jsonBody().jsonObject
                    assertEquals(UPLOAD_ID, body.getValue("p_upload_id").jsonPrimitive.content)
                    val values = body.getValue("p_trade").jsonObject
                    assertFalse(values.keys.any { it in setOf("id", "user_id", "image_ids") })
                    record.set(JsonObject(values + identity(42) + ("image_ids" to JsonPrimitive(IMAGE.value))))
                    respondRows(identity(42))
                }
                TABLE_PATH -> {
                    assertOwnedQuery(request, "eq.42")
                    if (request.method == HttpMethod.Patch) {
                        assertEquals("eq.${IMAGE.value}", request.url.parameters["image_ids"])
                        val values = request.jsonBody().jsonObject
                        assertEquals(JsonNull, values["image_ids"])
                        record.set(JsonObject(checkNotNull(record.get()) + values))
                        respondRows(identity(42))
                    } else {
                        respondRows(record.get())
                    }
                }
                "/storage/v1/object/authenticated/trade-images/$path" ->
                    respond(checkNotNull(cloudImage.get()), headers = headersOf(HttpHeaders.ContentType, "image/png"))
                "/storage/v1/object/trade-images" -> {
                    assertEquals(HttpMethod.Delete, request.method)
                    assertEquals(JsonArray(listOf(JsonPrimitive(path))), request.jsonBody().jsonObject["prefixes"])
                    assertEquals(JsonNull, record.get()?.get("image_ids"))
                    cloudImage.set(null)
                    respondJson("[]")
                }
                else -> error("Unexpected request ${request.url.encodedPath}")
            }
        }

        withRepository(stager = fixtureStager(staged), handler = handler) { repository, _ ->
            val trade = CompletedTrade(DAY, TradeFinalResult.breakEven())
            assertEquals(TradeId(42), repository.createTrade(trade, listOf(imageSource())))
        }
        assertTrue(staged.file.delete())

        // A separate client has the same cloud account but no local copy of the photo.
        withRepository(handler = handler) { secondary, _ ->
            val saved = checkNotNull(secondary.getTrade(TradeId(42)))
            assertEquals(listOf(IMAGE), saved.trade.details.imageIds)
            assertEquals("photo bytes", secondary.readTradeImage(saved.id, IMAGE) { source ->
                source.open().use { it.readBytes().decodeToString() }
            })
            secondary.updateTrade(saved.copy(trade = saved.trade.copy(details = TradeDetails())))
            assertNull(cloudImage.get())
        }
    }

    @Test
    fun `edit uploads a replacement and deleting its trade removes the accepted image list`() = runTest {
        val staged = stagedImage(REPLACEMENT, "replacement bytes")
        val removed = mutableListOf<String>()
        val original = row(42, DAY, "BE", null)
        withRepository(stager = fixtureStager(staged), handler = { request ->
            when (request.url.encodedPath) {
                TABLE_PATH -> {
                    assertOwnedQuery(request, "eq.42")
                    if (request.method == HttpMethod.Delete) {
                        assertTrue(checkNotNull(request.url.parameters["select"]).contains("image_ids"))
                        respondRows(JsonObject(identity(42) + ("image_ids" to JsonPrimitive(REPLACEMENT.value))))
                    } else {
                        respondRows(JsonObject(original + ("image_ids" to JsonPrimitive(IMAGE.value))))
                    }
                }
                "/rest/v1/rpc/begin_trade_image_upload" -> {
                    assertEquals("42", request.jsonBody().jsonObject.getValue("p_trade_id").jsonPrimitive.content)
                    respondRows(uploadReservation())
                }
                "/storage/v1/object/trade-images/$OWNER/42/${REPLACEMENT.value}" ->
                    respondJson("""{"Id":"replacement-file","Key":"stored-photo"}""")
                "/rest/v1/rpc/publish_trade_image_upload" -> {
                    val payload = request.jsonBody().jsonObject
                    assertEquals(IMAGE.value, payload.getValue("p_expected_image_ids").jsonPrimitive.content)
                    assertEquals(JsonArray(emptyList()), payload["p_retained_image_ids"])
                    assertFalse(payload.getValue("p_trade").jsonObject.containsKey("journal_date_epoch_day"))
                    respondRows(identity(42))
                }
                "/storage/v1/object/trade-images" -> {
                    assertEquals(HttpMethod.Delete, request.method)
                    removed += request.jsonBody().jsonObject.getValue("prefixes").jsonArray.single().jsonPrimitive.content
                    respondJson("[]")
                }
                else -> error("Unexpected request ${request.url.encodedPath}")
            }
        }) { repository, _ ->
            repository.updateTrade(SavedTrade(TradeId(42), CompletedTrade(DAY, TradeFinalResult.breakEven())), listOf(imageSource()))
            assertEquals(listOf("$OWNER/42/${IMAGE.value}"), removed)
            repository.deleteTrade(TradeId(42))
            assertEquals(listOf("$OWNER/42/${IMAGE.value}", "$OWNER/42/${REPLACEMENT.value}"), removed)
        }
    }

    @Test
    fun `a failed upload aborts the reservation without publishing the trade`() = runTest {
        val requests = mutableListOf<String>()
        val staged = stagedImage(IMAGE, "photo bytes")
        withRepository(stager = fixtureStager(staged), handler = { request ->
            val path = request.url.encodedPath.also(requests::add)
            when (path) {
                "/rest/v1/rpc/begin_trade_image_upload" -> respondRows(uploadReservation())
                "/storage/v1/object/trade-images/$OWNER/42/${IMAGE.value}" -> respond(
                    """{"message":"Upload unavailable","statusCode":"503"}""",
                    HttpStatusCode.ServiceUnavailable,
                    headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
                "/rest/v1/rpc/abort_trade_image_upload" -> respondJson("true")
                "/storage/v1/object/trade-images" -> respondJson("[]")
                else -> error("Unexpected request $path")
            }
        }) { repository, _ ->
            val trade = CompletedTrade(DAY, TradeFinalResult.breakEven())
            assertTrue(runCatching { repository.createTrade(trade, listOf(imageSource())) }.exceptionOrNull() is TradeImageWriteException)
            assertEquals(listOf(
                "/rest/v1/rpc/begin_trade_image_upload",
                "/storage/v1/object/trade-images/$OWNER/42/${IMAGE.value}",
                "/rest/v1/rpc/abort_trade_image_upload",
                "/storage/v1/object/trade-images",
            ), requests)
        }
    }

    @Test
    fun `online journal translates Supabase read errors and clears the snapshot when access is denied`() = runTest {
        val responseStatus = AtomicReference(HttpStatusCode.OK)
        withRepository(handler = { request ->
            assertOwnedQuery(request)
            val status = responseStatus.get()
            when (status) {
                HttpStatusCode.OK -> respondRows(
                    row(42, DAY, "BE", null).takeIf { request.url.parameters["id"] == "gt.0" },
                )
                else -> respond(
                    """{"message":"Provider diagnostics","code":"fixture"}""",
                    status,
                    headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }
        }) { remote, _ ->
            val journal = OnlineTradeRepository(remote, MutableStateFlow(true), backgroundScope)
            try {
                journal.setVisible(true)
                val first = journal.state.first { it.readStatus == OnlineJournalReadStatus.Current }
                assertEquals(TradeId(42), first.snapshot?.single()?.id)

                responseStatus.set(HttpStatusCode.ServiceUnavailable)
                journal.refresh()
                val unavailable = journal.state.first {
                    it.readStatus == OnlineJournalReadStatus.Failed(OnlineTradeProblem.SERVER)
                }
                assertEquals(first.snapshot, unavailable.snapshot)

                responseStatus.set(HttpStatusCode.Forbidden)
                journal.refresh()
                val denied = journal.state.first {
                    it.readStatus == OnlineJournalReadStatus.Failed(OnlineTradeProblem.ACCESS)
                }
                assertNull(denied.snapshot)

                responseStatus.set(HttpStatusCode.NotFound)
                journal.refresh()
                val notReady = journal.state.first {
                    it.readStatus == OnlineJournalReadStatus.Failed(OnlineTradeProblem.BACKEND_NOT_READY)
                }
                assertNull(notReady.snapshot)

                responseStatus.set(HttpStatusCode.OK)
                journal.refresh()
                assertEquals(first.snapshot, journal.state.first { it.readStatus == OnlineJournalReadStatus.Current }.snapshot)
            } finally {
                journal.close()
            }
        }
    }

    private fun stagedImage(id: TradeImageId, body: String) =
        StagedTradeImage(id, files.newFile().apply { writeText(body) }, "image/png")

    private fun fixtureStager(vararg images: StagedTradeImage) = object : TradeImageStager {
        override suspend fun <T> withStagedImages(
            sources: List<TradeImageSource>,
            useImages: suspend (List<StagedTradeImage>) -> T,
        ): T {
            assertEquals(sources.size, images.size)
            return useImages(images.asList())
        }
    }

    private fun imageSource() = TradeImageSource { error("Fixture data comes from the staged image") }

    private suspend fun withRepository(
        currentUser: () -> UserSession? = { verifiedSession() },
        stager: TradeImageStager = fixtureStager(),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: suspend (SupabaseTradeRepository, SupabaseTradeSession) -> Unit,
    ) {
        val session = SupabaseTradeSession(AuthUserId(OWNER), currentUser)
        val engine = MockEngine(handler)
        val client = createSupabaseTradeClient("https://tradelog-test.example", "sb_publishable_test", session, engine)
        try {
            block(SupabaseTradeRepository(client, session, stager), session)
        } finally {
            session.close()
            client.close()
            engine.close()
        }
    }

    private companion object {
        const val OWNER = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
        const val OTHER_OWNER = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"
        const val UPLOAD_ID = "eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee"
        const val TABLE_PATH = "/rest/v1/completed_trades"
        val DAY = GregorianJournalDate(LocalDate.of(2024, 2, 29))
        val IMAGE = TradeImageId("cccccccc-cccc-4ccc-8ccc-cccccccccccc")
        val REPLACEMENT = TradeImageId("dddddddd-dddd-4ddd-8ddd-dddddddddddd")

        fun uploadReservation() = buildJsonObject {
            put("upload_id", UPLOAD_ID)
            put("trade_id", 42L)
        }

        fun verifiedSession(owner: String = OWNER) = UserSession(
            accessToken = "account-access-token",
            refreshToken = "refresh-token",
            expiresIn = 3600,
            tokenType = "bearer",
            user = UserInfo(aud = "authenticated", id = owner, emailConfirmedAt = Instant.parse("2024-02-01T00:00:00Z")),
        )

        fun assertOwnedQuery(request: HttpRequestData, id: String? = null) {
            assertEquals("eq.$OWNER", request.url.parameters["user_id"])
            if (id != null) assertEquals(id, request.url.parameters["id"])
        }

        fun identity(id: Long, owner: String = OWNER) = buildJsonObject {
            put("id", id)
            put("user_id", owner)
        }

        fun row(id: Long, date: GregorianJournalDate, type: String, level: Int?, owner: String = OWNER) = buildJsonObject {
            identity(id, owner).forEach { (key, value) -> put(key, value) }
            put("journal_date_epoch_day", date.value.toEpochDay())
            put("result_type", type)
            put("result_level", level)
        }

        fun HttpRequestData.jsonBody(): JsonElement = Json.parseToJsonElement(
            (body as OutgoingContent.ByteArrayContent).bytes().decodeToString(),
        )

        fun MockRequestHandleScope.respondRows(row: JsonObject?) = respond(
            JsonArray(listOfNotNull(row)).toString(),
            HttpStatusCode.OK,
            headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
        )

        fun MockRequestHandleScope.respondJson(body: String) =
            respond(body, headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
    }
}
