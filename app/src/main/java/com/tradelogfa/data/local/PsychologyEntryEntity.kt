package com.tradelogfa.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.tradelogfa.domain.model.PsychologyEmotion
import com.tradelogfa.domain.model.PsychologyEntry
import com.tradelogfa.domain.model.PsychologyMood
import java.time.LocalDate

@Entity(tableName = "psychology_entries")
data class PsychologyEntryEntity(
    @PrimaryKey
    @ColumnInfo(name = "journal_date_epoch_day")
    val journalDateEpochDay: Long,
    @ColumnInfo(name = "pre_trade_mood")
    val preTradeMood: String?,
    @ColumnInfo(name = "post_trade_mood")
    val postTradeMood: String?,
    val discipline: Int?,
    val emotions: String,
    val triggers: String,
    val mistakes: String,
    val strengths: String,
    val lessons: String,
    @ColumnInfo(name = "next_day_intention")
    val nextDayIntention: String,
    val notes: String,
)

internal fun PsychologyEntry.toEntity() = PsychologyEntryEntity(
    journalDateEpochDay = date.toEpochDay(),
    preTradeMood = preTradeMood?.storageCode,
    postTradeMood = postTradeMood?.storageCode,
    discipline = discipline,
    emotions = emotions.sortedBy { it.storageCode }.joinToString(",") { it.storageCode },
    triggers = triggers,
    mistakes = mistakes,
    strengths = strengths,
    lessons = lessons,
    nextDayIntention = nextDayIntention,
    notes = notes,
)

internal fun PsychologyEntryEntity.toDomain() = PsychologyEntry(
    date = LocalDate.ofEpochDay(journalDateEpochDay),
    preTradeMood = preTradeMood?.let { code -> PsychologyMood.entries.single { it.storageCode == code } },
    postTradeMood = postTradeMood?.let { code -> PsychologyMood.entries.single { it.storageCode == code } },
    discipline = discipline,
    emotions = if (emotions.isEmpty()) emptySet() else emotions.split(',').map { code ->
        PsychologyEmotion.entries.single { it.storageCode == code }
    }.toSet(),
    triggers = triggers,
    mistakes = mistakes,
    strengths = strengths,
    lessons = lessons,
    nextDayIntention = nextDayIntention,
    notes = notes,
)
