package dev.ankiracha.data.db

import androidx.room.TypeConverter
import dev.ankiracha.domain.DayOutcome
import java.time.LocalDate

/** Las fechas se guardan como día epoch (Long): ordenan bien y no dependen de la zona. */
class Converters {
    @TypeConverter fun dateToEpochDay(date: LocalDate?): Long? = date?.toEpochDay()
    @TypeConverter fun epochDayToDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter fun outcomeToString(outcome: DayOutcome?): String? = outcome?.name
    @TypeConverter fun stringToOutcome(value: String?): DayOutcome? = value?.let(DayOutcome::valueOf)
}
