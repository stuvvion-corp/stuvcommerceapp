package org.stuvvion.commerce.app.core

import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Fecha y hora de Ecuador continental (UTC−5, sin horario de verano): "2026-12-22T23:40:10Z" → "2026-12-22 18:40". */
fun localTime(iso: String): String = (Instant.parse(iso) - 5.hours).toString().take(16).replace('T', ' ')

/** Día de Ecuador ("2026-12-24") → instante en que empieza. null si no es una fecha. */
fun dayStart(day: String): Instant? = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(day)) runCatching { Instant.parse("${day}T05:00:00Z") }.getOrNull() else null

/** Instante en que termina ese día. */
fun dayEnd(day: String): Instant? = dayStart(day)?.plus(24.hours)
