package com.tradelogfa.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import java.time.LocalDate

@Entity(
    tableName = "completed_trades",
    indices = [
        Index(
            value = ["journal_date_epoch_day"],
            name = "index_completed_trades_journal_date",
        ),
    ],
)
data class TradeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "journal_date_epoch_day")
    val journalDateEpochDay: Long,
    @ColumnInfo(name = "result_type")
    val resultType: FinalResultType,
    @ColumnInfo(name = "result_level")
    val resultLevel: Int?,
) {
    init {
        require(id >= 0) { "A trade entity ID cannot be negative." }
        TradeFinalResult(resultType, resultLevel)
    }
}

class FinalResultTypeConverter {
    @TypeConverter
    fun fromStorage(value: String): FinalResultType = when (value) {
        TAKE_PROFIT_CODE -> FinalResultType.TAKE_PROFIT
        STOP_LOSS_CODE -> FinalResultType.STOP_LOSS
        BREAK_EVEN_CODE -> FinalResultType.BREAK_EVEN
        MANUAL_CLOSE_CODE -> FinalResultType.MANUAL_CLOSE
        else -> throw IllegalArgumentException("Unknown stored final result code: $value")
    }

    @TypeConverter
    fun toStorage(value: FinalResultType): String = when (value) {
        FinalResultType.TAKE_PROFIT -> TAKE_PROFIT_CODE
        FinalResultType.STOP_LOSS -> STOP_LOSS_CODE
        FinalResultType.BREAK_EVEN -> BREAK_EVEN_CODE
        FinalResultType.MANUAL_CLOSE -> MANUAL_CLOSE_CODE
    }

    private companion object {
        const val TAKE_PROFIT_CODE = "TP"
        const val STOP_LOSS_CODE = "SL"
        const val BREAK_EVEN_CODE = "BE"
        const val MANUAL_CLOSE_CODE = "MC"
    }
}

internal fun CompletedTrade.toEntity(id: Long = 0): TradeEntity = TradeEntity(
    id = id,
    journalDateEpochDay = journalDate.value.toEpochDay(),
    resultType = finalResult.type,
    resultLevel = finalResult.level,
)

internal fun SavedTrade.toEntity(): TradeEntity = trade.toEntity(id.value)

internal fun TradeEntity.toDomain(): SavedTrade = SavedTrade(
    id = TradeId(id),
    trade = CompletedTrade(
        journalDate = GregorianJournalDate(LocalDate.ofEpochDay(journalDateEpochDay)),
        finalResult = TradeFinalResult(resultType, resultLevel),
    ),
)
