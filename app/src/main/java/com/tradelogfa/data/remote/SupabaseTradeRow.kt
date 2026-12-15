package com.tradelogfa.data.remote

import com.tradelogfa.data.local.FinalResultTypeConverter
import com.tradelogfa.data.local.TradeEntity
import com.tradelogfa.data.local.toDomain
import com.tradelogfa.data.local.toEntity
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

internal const val TRADE_ID_COLUMN = "id"
internal const val TRADE_OWNER_COLUMN = "user_id"
internal const val TRADE_DATE_COLUMN = "journal_date_epoch_day"

private val resultConverter = FinalResultTypeConverter()

// Reuse the existing storage codes, date encoding and detail mapping. Nulls explicitly clear optional fields.
internal fun CompletedTrade.toSupabaseValues(includeDate: Boolean): JsonObject {
    val row = toEntity()
    return buildJsonObject {
        if (includeDate) put(TRADE_DATE_COLUMN, row.journalDateEpochDay)
        put("result_type", resultConverter.toStorage(row.resultType))
        put("result_level", row.resultLevel)
        put("symbol", row.symbol)
        put("direction", row.direction)
        put("timeframe_minutes", row.timeframeMinutes)
        put("session", row.session)
        put("setups", row.setups)
        put("market_conditions", row.marketConditions)
        put("entry_reason", row.entryReason)
        put("mistakes", row.mistakes)
        put("strengths", row.strengths)
        put("lesson", row.lesson)
        put("description", row.description)
        put(TRADE_IMAGES_COLUMN, row.imageIds)
    }
}

internal fun JsonObject.tradeIdFor(owner: AuthUserId): TradeId {
    check(text(TRADE_OWNER_COLUMN) == owner.value) { "The server returned a trade for a different account." }
    return TradeId(getValue(TRADE_ID_COLUMN).jsonPrimitive.long)
}

internal fun JsonObject.toSavedTrade(owner: AuthUserId): SavedTrade = TradeEntity(
    id = tradeIdFor(owner).value,
    journalDateEpochDay = getValue(TRADE_DATE_COLUMN).jsonPrimitive.long,
    resultType = resultConverter.fromStorage(getValue("result_type").jsonPrimitive.content),
    resultLevel = text("result_level")?.toInt(),
    symbol = text("symbol"),
    direction = text("direction"),
    timeframeMinutes = text("timeframe_minutes")?.toInt(),
    session = text("session"),
    setups = text("setups"),
    marketConditions = text("market_conditions"),
    entryReason = text("entry_reason"),
    mistakes = text("mistakes"),
    strengths = text("strengths"),
    lesson = text("lesson"),
    description = text("description"),
    imageIds = text(TRADE_IMAGES_COLUMN),
).toDomain()

private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
