package com.example.connectors

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/**
 * Parses explicit imperative requests for common phone actions (timers, alarms, calendar events,
 * email drafts, SMS drafts) and launches the corresponding Android system Intent with 1 tap.
 * No extra dangerous permissions or API keys are required.
 */
object PhoneActionsHelper {

    sealed interface PhoneAction {
        val chipLabel: String
        val summary: String

        data class SetTimer(
            val seconds: Int,
            val label: String?
        ) : PhoneAction {
            override val chipLabel: String = "Set ${formatDuration(seconds)} timer"
            override val summary: String = buildString {
                append("timer for ${formatDuration(seconds)}")
                if (!label.isNullOrBlank()) append(" labeled \"$label\"")
            }
        }

        data class SetAlarm(
            val hour: Int,
            val minute: Int,
            val label: String?
        ) : PhoneAction {
            override val chipLabel: String = "Set alarm for ${formatTime(hour, minute)}"
            override val summary: String = buildString {
                append("alarm for ${formatTime(hour, minute)}")
                if (!label.isNullOrBlank()) append(" labeled \"$label\"")
            }
        }

        data class AddCalendarEvent(
            val title: String,
            val startMillis: Long,
            val endMillis: Long,
            val description: String?
        ) : PhoneAction {
            override val chipLabel: String = "Add to Calendar"
            override val summary: String = "calendar event \"$title\""
        }

        data class DraftEmail(
            val to: String?,
            val subject: String?,
            val body: String?
        ) : PhoneAction {
            override val chipLabel: String = if (!to.isNullOrBlank()) "Draft email" else "Compose email"
            override val summary: String = buildString {
                append("email draft")
                if (!to.isNullOrBlank()) append(" to $to")
                if (!subject.isNullOrBlank()) append(" (subject: \"$subject\")")
            }
        }

        data class DraftText(
            val recipient: String?,
            val body: String?
        ) : PhoneAction {
            override val chipLabel: String = "Draft text"
            override val summary: String = buildString {
                append("text message draft")
                if (!recipient.isNullOrBlank()) append(" to $recipient")
            }
        }
    }

    private val EMAIL_ADDRESS_RE = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val PHONE_NUMBER_RE = Regex("""\+?\d[\d\s\-()]{6,}\d""")

    private val TIMER_TRIGGER_RE = Regex(
        """\b(set|start|create|run|put\s+on)\s+(a\s+)?(.{0,24}?\s+)?timer\b|\btimer\s+for\s+\d""",
        RegexOption.IGNORE_CASE
    )
    private val TIMER_DURATION_RE = Regex(
        """(\d+)\s*(h|hr|hrs|hour|hours|m|min|mins|minute|minutes|s|sec|secs|second|seconds)\b""",
        RegexOption.IGNORE_CASE
    )

    private val ALARM_TRIGGER_RE = Regex(
        """\b(set|create|add)\s+(an?\s+)?alarm\b|\bwake\s+me(\s+up)?\s+at\b|\balarm\s+for\s+\d""",
        RegexOption.IGNORE_CASE
    )
    private val TIME_RE = Regex(
        """\b(\d{1,2})(?::(\d{2}))?\s*(a\.?m\.?|p\.?m\.?)?\b""",
        RegexOption.IGNORE_CASE
    )

    private val CALENDAR_TRIGGER_RE = Regex(
        """\b(add|create|schedule|put)\s+(an?\s+)?(calendar\s+event|event|meeting|appointment|reminder)\b|\bon\s+my\s+calendar\b""",
        RegexOption.IGNORE_CASE
    )

    private val EMAIL_TRIGGER_RE = Regex(
        """\b(draft|compose|write|send)\s+(an?\s+)?email\b|\bemail\s+[A-Za-z0-9._%+\-]+@""",
        RegexOption.IGNORE_CASE
    )

    private val SMS_TRIGGER_RE = Regex(
        """\b(draft|compose|write|send)\s+(a\s+)?(text|sms|text\s+message)\b""",
        RegexOption.IGNORE_CASE
    )

    private val QUESTION_GUARD_RE = Regex(
        """^\s*(how\s+do|how\s+can|how\s+to|what\s+is|why\s+does|explain)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parseActionRequest(message: String): PhoneAction? {
        val clean = message.trim()
        if (clean.length < 6 || clean.length > 500) return null
        if ("```" in clean) return null
        if (QUESTION_GUARD_RE.containsMatchIn(clean)) return null

        parseTimer(clean)?.let { return it }
        parseAlarm(clean)?.let { return it }
        parseCalendarEvent(clean)?.let { return it }
        parseEmail(clean)?.let { return it }
        parseText(clean)?.let { return it }
        return null
    }

    private fun parseTimer(message: String): PhoneAction.SetTimer? {
        if (!TIMER_TRIGGER_RE.containsMatchIn(message)) return null
        var totalSeconds = 0
        TIMER_DURATION_RE.findAll(message).forEach { match ->
            val value = match.groupValues[1].toIntOrNull() ?: return@forEach
            val unit = match.groupValues[2].lowercase(Locale.ROOT)
            totalSeconds += when {
                unit.startsWith("h") -> value * 3600
                unit.startsWith("m") -> value * 60
                else -> value
            }
        }
        if (totalSeconds <= 0 || totalSeconds > 24 * 3600) return null

        val labelMatch = Regex(
            """\b(?:called|named|labeled|for)\s+([A-Za-z][A-Za-z0-9 '\-]{1,40})$""",
            RegexOption.IGNORE_CASE
        ).find(message.trimEnd('.', '!', '?'))
        val rawLabel = labelMatch?.groupValues?.get(1)?.trim()
            ?.takeUnless { TIMER_DURATION_RE.containsMatchIn(it) }
            ?.take(40)
        return PhoneAction.SetTimer(seconds = totalSeconds, label = rawLabel)
    }

    private fun parseAlarm(message: String): PhoneAction.SetAlarm? {
        if (!ALARM_TRIGGER_RE.containsMatchIn(message)) return null
        val match = TIME_RE.findAll(message).firstOrNull { m ->
            val h = m.groupValues[1].toIntOrNull() ?: return@firstOrNull false
            val min = m.groupValues[2].toIntOrNull() ?: 0
            val ampm = m.groupValues[3]
            h in 0..23 && min in 0..59 && (ampm.isNotBlank() || m.groupValues[2].isNotBlank() || h in 1..23)
        } ?: return null

        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        val ampm = match.groupValues[3].lowercase(Locale.ROOT).replace(".", "")
        if (ampm == "pm" && hour in 1..11) hour += 12
        if (ampm == "am" && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) return null

        val labelMatch = Regex(
            """\b(?:called|named|labeled)\s+([A-Za-z0-9 '\-]{1,40})$""",
            RegexOption.IGNORE_CASE
        ).find(message.trimEnd('.', '!', '?'))
        return PhoneAction.SetAlarm(
            hour = hour,
            minute = minute,
            label = labelMatch?.groupValues?.get(1)?.trim()?.take(40)
        )
    }

    private fun parseCalendarEvent(message: String): PhoneAction.AddCalendarEvent? {
        if (!CALENDAR_TRIGGER_RE.containsMatchIn(message)) return null
        val lower = message.lowercase(Locale.ROOT)
        val zone = ZoneId.systemDefault()
        val baseDate = when {
            "day after tomorrow" in lower -> LocalDate.now(zone).plusDays(2)
            "tomorrow" in lower -> LocalDate.now(zone).plusDays(1)
            else -> LocalDate.now(zone)
        }

        val timeMatch = Regex(
            """\bat\s+(\d{1,2})(?::(\d{2}))?\s*(a\.?m\.?|p\.?m\.?)?\b""",
            RegexOption.IGNORE_CASE
        ).find(message)
        val startTime = if (timeMatch != null) {
            var h = (timeMatch.groupValues[1].toIntOrNull() ?: 9).coerceIn(0, 23)
            val m = (timeMatch.groupValues[2].toIntOrNull() ?: 0).coerceIn(0, 59)
            val ampm = timeMatch.groupValues[3].lowercase(Locale.ROOT).replace(".", "")
            if (ampm == "pm" && h in 1..11) h += 12
            if (ampm == "am" && h == 12) h = 0
            LocalTime.of(h, m)
        } else {
            val now = LocalTime.now(zone)
            if (baseDate == LocalDate.now(zone)) {
                LocalTime.of(((now.hour + 1) % 24), 0)
            } else {
                LocalTime.of(9, 0)
            }
        }

        val startMillis = baseDate.atTime(startTime).atZone(zone).toInstant().toEpochMilli()
        val endMillis = startMillis + 60 * 60 * 1000L

        val strippedTitle = message
            .replace(Regex("""^\s*(?:please\s+)?(?:add|create|schedule|put)\s+(?:an?\s+)?(?:calendar\s+event|event|meeting|appointment|reminder)\s*(?:called|named|for|to|:)?\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\bon\s+my\s+calendar\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(?:tomorrow|today|day after tomorrow)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\bat\s+\d{1,2}(?::\d{2})?\s*(?:a\.?m\.?|p\.?m\.?)?\b""", RegexOption.IGNORE_CASE), "")
            .trim()
            .trim('.', ',', ':', '!', '?', '"', '\'')
            .replace(Regex("""\s+"""), " ")
            .ifBlank { "New event" }
            .take(80)

        return PhoneAction.AddCalendarEvent(
            title = strippedTitle,
            startMillis = startMillis,
            endMillis = endMillis,
            description = message.take(300)
        )
    }

    private fun parseEmail(message: String): PhoneAction.DraftEmail? {
        if (!EMAIL_TRIGGER_RE.containsMatchIn(message)) return null
        val to = EMAIL_ADDRESS_RE.find(message)?.value
        val subjectMatch = Regex(
            """\b(?:subject|about|regarding)\s*[:\-]?\s*([^.;\n]{2,100})""",
            RegexOption.IGNORE_CASE
        ).find(message)
        val bodyMatch = Regex(
            """\b(?:saying|body|message)\s*[:\-]?\s*(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(message)
        return PhoneAction.DraftEmail(
            to = to,
            subject = subjectMatch?.groupValues?.get(1)?.trim()?.take(100),
            body = bodyMatch?.groupValues?.get(1)?.trim()?.take(500)
        )
    }

    private fun parseText(message: String): PhoneAction.DraftText? {
        if (!SMS_TRIGGER_RE.containsMatchIn(message)) return null
        val phone = PHONE_NUMBER_RE.find(message)?.value?.replace(Regex("""[\s\-()]"""), "")
        val bodyMatch = Regex(
            """\b(?:saying|that says|message)\s*[:\-]?\s*(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(message)
        return PhoneAction.DraftText(
            recipient = phone,
            body = bodyMatch?.groupValues?.get(1)?.trim()?.take(500)
        )
    }

    fun launch(context: Context, action: PhoneAction): Boolean {
        val intent = when (action) {
            is PhoneAction.SetTimer -> Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                if (!action.label.isNullOrBlank()) {
                    putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
                }
            }
            is PhoneAction.SetAlarm -> Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, action.hour)
                putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                if (!action.label.isNullOrBlank()) {
                    putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
                }
            }
            is PhoneAction.AddCalendarEvent -> Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, action.title)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, action.startMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, action.endMillis)
                if (!action.description.isNullOrBlank()) {
                    putExtra(CalendarContract.Events.DESCRIPTION, action.description)
                }
            }
            is PhoneAction.DraftEmail -> Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                if (!action.to.isNullOrBlank()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(action.to))
                }
                if (!action.subject.isNullOrBlank()) {
                    putExtra(Intent.EXTRA_SUBJECT, action.subject)
                }
                if (!action.body.isNullOrBlank()) {
                    putExtra(Intent.EXTRA_TEXT, action.body)
                }
            }
            is PhoneAction.DraftText -> Intent(Intent.ACTION_SENDTO).apply {
                val number = action.recipient.orEmpty()
                data = Uri.parse("smsto:${Uri.encode(number)}")
                if (!action.body.isNullOrBlank()) {
                    putExtra("sms_body", action.body)
                }
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun formatDuration(totalSeconds: Int): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return buildList {
            if (h > 0) add("${h}h")
            if (m > 0) add("${m}m")
            if (s > 0 && h == 0) add("${s}s")
        }.joinToString(" ").ifBlank { "${totalSeconds}s" }
    }

    private fun formatTime(hour: Int, minute: Int): String {
        val period = if (hour >= 12) "PM" else "AM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return if (minute == 0) "$displayHour $period" else String.format(Locale.US, "%d:%02d %s", displayHour, minute, period)
    }
}
