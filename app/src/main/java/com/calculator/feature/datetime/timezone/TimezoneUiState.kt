package com.calculator.feature.datetime.timezone

import java.time.LocalDateTime

/**
 * UI state for the timezone converter.
 *
 * Bidirectional edit: both [fromTime] and [toTime] are editable. The
 * one the user last touched is the [lastEdited] "source", and the
 * other is recomputed by the ViewModel via
 * [com.calculator.core.domain.datetime.TimezoneConverter.convert].
 *
 * @property fromZone IANA zone id for the source side.
 * @property fromTime Wall-clock time in [fromZone].
 * @property toZone IANA zone id for the target side.
 * @property toTime Wall-clock time in [toZone].
 * @property lastEdited Which side is the source - the OTHER one
 *   recomputes when units, zones, or times change.
 * @property pickerOpen Which picker, if any, is currently visible.
 */
data class TimezoneUiState(
    val fromZone: String = "UTC",
    val fromTime: LocalDateTime,
    val toZone: String = "Asia/Kolkata",
    val toTime: LocalDateTime,
    val lastEdited: Side = Side.From,
    val pickerOpen: Picker? = null,
) {
    /** Which side the user last edited. */
    enum class Side { From, To }

    /** Active modal sub-picker, if any. */
    sealed interface Picker {
        /** The picker for the from time zone. */
        data object FromZone : Picker

        /** The picker for the to time zone. */
        data object ToZone : Picker

        /** The date picker for the from side. */
        data object FromDate : Picker

        /** The time picker for the from side. */
        data object FromTime : Picker

        /** The date picker for the to side. */
        data object ToDate : Picker

        /** The time picker for the to side. */
        data object ToTime : Picker
    }
}
