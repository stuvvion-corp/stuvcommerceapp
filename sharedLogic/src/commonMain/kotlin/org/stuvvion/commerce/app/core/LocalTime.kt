package org.stuvvion.commerce.app.core

import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Fecha y hora de Ecuador continental (UTC−5, sin horario de verano): "2026-12-22T23:40:10Z" → "2026-12-22 18:40". */
fun localTime(iso: String): String = (Instant.parse(iso) - 5.hours).toString().take(16).replace('T', ' ')
