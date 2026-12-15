package com.tradelogfa.data.remote

import com.tradelogfa.data.local.StagedTradeImage
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.github.jan.supabase.storage.upload
import io.ktor.http.ContentType
import java.util.UUID
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

internal const val TRADE_IMAGES_COLUMN = "image_ids"

internal data class TradeImageUpload(val id: UUID, val tradeId: TradeId)
internal data class TradeImageObject(val tradeId: TradeId, val imageId: TradeImageId)

internal class SupabaseTradeImages(private val client: SupabaseClient, private val owner: AuthUserId) {
    private val bucket get() = client.storage.from("trade-images")

    suspend fun begin(tradeId: TradeId?, ids: List<TradeImageId>): TradeImageUpload {
        val result = client.postgrest.rpc("begin_trade_image_upload", buildJsonObject {
            put("p_trade_id", tradeId?.value)
            putImageIds("p_image_ids", ids)
        }).decodeList<JsonObject>().single()
        val allocatedId = TradeId(result.getValue("trade_id").jsonPrimitive.long)
        check(tradeId == null || allocatedId == tradeId) { "Upload reservation returned a different trade." }
        return TradeImageUpload(UUID.fromString(result.getValue("upload_id").jsonPrimitive.content), allocatedId)
    }

    suspend fun upload(tradeId: TradeId, image: StagedTradeImage) {
        bucket.upload(path(TradeImageObject(tradeId, image.id)), image.file) {
            upsert = false
            contentType = ContentType.parse(image.mimeType)
        }
    }

    suspend fun publish(
        reservation: TradeImageUpload,
        trade: CompletedTrade,
        previousImages: List<TradeImageId>?,
    ): TradeId {
        val values = trade.toSupabaseValues(includeDate = previousImages == null)
        val row = client.postgrest.rpc("publish_trade_image_upload", buildJsonObject {
            put("p_upload_id", reservation.id.toString())
            put("p_trade", JsonObject(values - TRADE_IMAGES_COLUMN))
            put("p_expected_image_ids", previousImages?.toStorageImageIds())
            putImageIds("p_retained_image_ids", trade.details.imageIds)
        }).decodeList<JsonObject>().single()
        return row.tradeIdFor(owner).also {
            check(it == reservation.tradeId) { "Published a different trade than the upload reservation." }
        }
    }

    suspend fun abort(reservation: TradeImageUpload): Boolean = client.postgrest.rpc(
        "abort_trade_image_upload",
        buildJsonObject { put("p_upload_id", reservation.id.toString()) },
    ).decodeAs<Boolean>()

    suspend fun download(image: TradeImageObject): ByteArray = bucket.downloadAuthenticated(path(image))

    suspend fun delete(images: Collection<TradeImageObject>) = bucket.delete(images.map(::path))

    private fun path(image: TradeImageObject): String = "${owner.value}/${image.tradeId.value}/${image.imageId.value}"

    private fun kotlinx.serialization.json.JsonObjectBuilder.putImageIds(key: String, ids: List<TradeImageId>) {
        putJsonArray(key) { ids.forEach { add(it.value) } }
    }
}

internal fun List<TradeImageId>.toStorageImageIds(): String? =
    takeIf { it.isNotEmpty() }?.joinToString(",") { it.value }
