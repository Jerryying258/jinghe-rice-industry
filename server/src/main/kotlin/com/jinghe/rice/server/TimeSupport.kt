package com.jinghe.rice.server

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

val storeZone: ZoneId = ZoneId.of("Asia/Shanghai")

fun nowIso(): String = Instant.now().toString()

fun todayStartIso(): String =
    LocalDate.now(storeZone).atStartOfDay(storeZone).toInstant().toString()

fun rangeStartIso(days: Int): String =
    LocalDate.now(storeZone).minusDays((days - 1).toLong()).atStartOfDay(storeZone).toInstant().toString()

fun Instant.isOlderThan(hours: Long): Boolean =
    isBefore(Instant.now().minusSeconds(hours * 3600))

fun String.instantOrNull(): Instant? = runCatching { Instant.parse(this) }.getOrNull()
