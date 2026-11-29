package com.focuslauncher.data

import androidx.room.TypeConverter

class Converters {
    @TypeConverter fun effortToString(value: Effort): String = value.name
    @TypeConverter fun stringToEffort(value: String): Effort = Effort.valueOf(value)
    @TypeConverter fun statusToString(value: TaskStatus): String = value.name
    @TypeConverter fun stringToStatus(value: String): TaskStatus = TaskStatus.valueOf(value)
    @TypeConverter fun phaseToString(value: LimiterPhase): String = value.name
    @TypeConverter fun stringToPhase(value: String): LimiterPhase = LimiterPhase.valueOf(value)
}
