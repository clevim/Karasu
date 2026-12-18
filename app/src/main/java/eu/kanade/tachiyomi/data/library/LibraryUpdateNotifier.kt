package eu.kanade.tachiyomi.data.library

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.LibraryManga
import eu.kanade.tachiyomi.data.notification.NotificationHandler
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.chapter.ChapterUtil.Companion.preferredChapterName
import eu.kanade.tachiyomi.util.lang.chop
import eu.kanade.tachiyomi.util.system.notification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notificationColor
import eu.kanade.tachiyomi.util.system.notificationManager
import uy.kohesive.injekt.injectLazy
import karasu.domain.manga.interactor.GetManga
import karasu.domain.manga.models.cover
import karasu.domain.manga.failures.FailureCause
import karasu.domain.manga.failures.causeOf
import karasu.domain.manga.failures.isConnectionFailure
import karasu.i18n.MR
import dev.icerock.moko.resources.StringResource
import karasu.util.lang.getString
import android.R as AR

class LibraryUpdateNotifier(private val context: Context) {

    private val preferences: PreferencesHelper by injectLazy()
    private val getManga: GetManga by injectLazy()
    private val sourceManager: SourceManager by injectLazy()

    /** Written from every update coroutine; a lost write only costs one extra notification. */
    @Volatile
    private var lastProgressAt = 0L

    /**
     * Pending intent of action that cancels the library update
     */
    private val cancelIntent by lazy {
        NotificationReceiver.cancelLibraryUpdatePendingBroadcast(context)
    }

    /**
     * Bitmap of the app for notifications.
     */
    private val notificationBitmap by lazy {
        BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
    }

    /**
     * Cached progress notification to avoid creating a lot.
     */
    val progressNotificationBuilder by lazy {
        context.notificationBuilder(Notifications.CHANNEL_LIBRARY_PROGRESS) {
            setContentTitle(context.getString(MR.strings.updating_library))
            setSmallIcon(R.drawable.ic_refresh_24dp)
            setLargeIcon(notificationBitmap)
            setOngoing(true)
            setOnlyAlertOnce(true)
            setProgress(0, 0, true)
            setRequestPromotedOngoing(true)
            color = context.notificationColor()
            addAction(R.drawable.ic_close_24dp, context.getString(AR.string.cancel), cancelIntent)
        }
    }

    /**
     * Shows the notification containing the currently updating manga and the progress.
     *
     * @param manga the manga that's being updated.
     * @param current the current progress.
     * @param total the total progress.
     */
    /**
     * Rate limited because it is called once per manga from several coroutines at once: with a
     * fast source that is dozens of binder round trips a second for a bar nobody can read at
     * that speed. The last entry always posts so the bar never stops short of the total.
     */
    fun showProgressNotification(manga: Manga, current: Int, total: Int) {
        val now = SystemClock.elapsedRealtime()
        if (current > 0 && current < total - 1 && now - lastProgressAt < PROGRESS_INTERVAL_MS) {
            return
        }
        lastProgressAt = now
        context.notificationManager.notify(
            Notifications.ID_LIBRARY_PROGRESS,
            progressNotificationBuilder
                .setContentTitle("${context.getString(MR.strings.updating_library)} (${current + 1}/$total)")
                .setContentText(if (preferences.hideNotificationContent().get()) null else manga.title)
                .setProgress(total, current, false)
                .setShortCriticalText("${current + 1}/$total")
                .build(),
        )
    }

    /**
     * The series that did not update, with their covers fanned out and, per series, the reason in
     * a few words. Tapping opens the panel that says what to do with each one.
     *
     * [hasBrokenSources] adds a shortcut to the panel that explains the failures by source.
     * Only offered when there is actually something there: a run that failed once on a timeout
     * leaves the panel empty, and sending someone to an empty screen is worse than not offering.
     */
    suspend fun showUpdateErrorNotification(failed: Map<Manga, String>, uri: Uri, hasBrokenSources: Boolean = false) {
        if (failed.isEmpty()) {
            return
        }
        val hidden = preferences.hideNotificationContent().get()
        val icon = if (hidden) null else CoverNotificationIcons.fan(context, failed.keys.toList(), ICON_SIZE)
        context.notificationManager.notify(
            Notifications.ID_LIBRARY_ERROR,
            context.notificationBuilder(Notifications.CHANNEL_LIBRARY_ERROR) {
                setContentTitle(context.getString(MR.plurals.notification_series_failed, failed.size, failed.size))
                setContentText(context.getString(MR.strings.notification_series_failed_text))
                if (!hidden) {
                    icon?.let { setLargeIcon(it) }
                    setStyle(
                        NotificationCompat.InboxStyle()
                            .setSummaryText(context.getString(MR.strings.notification_series_failed_text))
                            .also { inbox ->
                                failed.entries.take(MAX_LINES).forEach { (manga, message) ->
                                    inbox.addLine("${manga.title.chop(TITLE_MAX_LEN)} · ${context.getString(shortFailure(message))}")
                                }
                                if (failed.size > MAX_LINES) {
                                    inbox.addLine(context.getString(MR.plurals.notification_and_n_more, failed.size - MAX_LINES, failed.size - MAX_LINES))
                                }
                            },
                    )
                }
                setContentIntent(NotificationReceiver.openUpdateErrorsPendingActivity(context))
                setSmallIcon(R.drawable.ic_karasu)
                color = context.notificationColor()
                if (hasBrokenSources) {
                    addAction(
                        R.drawable.ic_warning_white_24dp,
                        context.getString(MR.strings.broken_sources),
                        NotificationReceiver.openBrokenSourcesPendingActivity(context),
                    )
                }
                addAction(
                    R.drawable.ic_file_open_24dp,
                    context.getString(MR.strings.open_log),
                    NotificationReceiver.openErrorOrSkippedLogPendingActivity(context, uri),
                )
            }
                .build(),
        )
    }

    /** The reason a series failed, in a few words: the stored message is often a stack of jargon. */
    private fun shortFailure(message: String?): StringResource {
        return when (causeOf(message)) {
            FailureCause.OUTDATED_EXTENSION -> MR.strings.failure_short_outdated
            FailureCause.SOURCE_REFUSED -> MR.strings.failure_short_refused
            FailureCause.UNKNOWN -> when {
                isConnectionFailure(message) -> MR.strings.failure_short_connection
                else -> MR.strings.failure_short_other
            }
        }
    }

    /**
     * Series a run left out on purpose, counted by the rule that left them out, with a shortcut
     * to the library settings where those rules live. Most runs that skip dozens skip them for
     * having unread chapters, which is a setting, not a problem.
     */
    fun showUpdateSkippedNotification(skipped: Map<Manga, StringResource>, uri: Uri) {
        if (skipped.isEmpty()) {
            return
        }
        val counts = skipped.values.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
        val lines = counts.map { (reason, count) -> context.getString(skippedCount(reason), count, count) }
        val settings = NotificationReceiver.openLibrarySettingsPendingActivity(context)
        context.notificationManager.notify(
            Notifications.ID_LIBRARY_SKIPPED,
            context.notificationBuilder(Notifications.CHANNEL_LIBRARY_SKIPPED) {
                setContentTitle(context.getString(MR.plurals.notification_series_skipped, skipped.size, skipped.size))
                setContentText(lines.joinToString(" · "))
                setStyle(
                    NotificationCompat.InboxStyle()
                        .setSummaryText(context.getString(MR.strings.notification_series_skipped_text))
                        .also { inbox -> lines.forEach(inbox::addLine) },
                )
                setContentIntent(settings)
                setSmallIcon(R.drawable.ic_karasu)
                color = context.notificationColor()
                addAction(R.drawable.ic_settings_24dp, context.getString(MR.strings.notification_library_settings), settings)
                addAction(
                    R.drawable.ic_file_open_24dp,
                    context.getString(MR.strings.notification_see_list),
                    NotificationReceiver.openErrorOrSkippedLogPendingActivity(context, uri),
                )
            }
                .build(),
        )
    }

    private fun skippedCount(reason: StringResource) = when (reason) {
        MR.strings.skipped_reason_not_caught_up -> MR.plurals.skipped_count_unread
        MR.strings.skipped_reason_completed -> MR.plurals.skipped_count_completed
        MR.strings.skipped_reason_not_started -> MR.plurals.skipped_count_not_started
        else -> MR.plurals.skipped_count_not_always
    }

    /**
     * Names of the sources that lent chapters to this batch, keyed by the manga row they came from.
     *
     * Resolved once for the whole batch rather than per chapter: a merged manga contributes a run
     * of chapters from the same row, and this runs on every library update.
     */
    private suspend fun borrowedSourceNames(
        updates: Map<LibraryManga, Array<Chapter>>,
    ): Map<Long, String> = updates
        .flatMap { (manga, chapters) ->
            chapters.mapNotNull { it.manga_id }.filter { it != manga.manga.id }
        }
        .distinct()
        .mapNotNull { rowId ->
            getManga.awaitById(rowId)?.let { rowId to sourceManager.getOrStub(it.source).name }
        }
        .toMap()

    /**
     * Shows the notification containing the result of the update done by the service.
     *
     * Suspends until the notifications are actually posted. Building them loads a cover per manga,
     * which is disk or network work; firing this off into a scope the caller does not wait on let
     * the update job return, and WorkManager tears the process down as soon as it does — so on a
     * background run the chapters landed in the library and the notification never arrived.
     *
     * @param newUpdates a list of manga with new updates.
     */
    suspend fun showResultNotification(newUpdates: Map<LibraryManga, Array<Chapter>>) {
        // create a copy of the list since it will be cleared by the time it is used
        val updates = newUpdates.toMap()
        val notifications = ArrayList<Pair<Notification, Int>>()
        val hidden = preferences.hideNotificationContent().get()
        // Android 7 and later bundle children under a summary and never show the summary's own
        // content or large icon while any child is there: that is why the fan of covers never
        // appeared. So several series get one notification of their own, fan and all; one series
        // keeps its notification with its cover and the mark-as-read and view actions.
        val combined = updates.size > 1
        val lines = ArrayList<String>()
        if (!hidden) {
            val borrowedFrom = borrowedSourceNames(updates)
            updates.forEach {
                val manga = it.key
                val chapters = it.value
                val chapterNames = chapters.map { chapter ->
                    val name = chapter.preferredChapterName(context, manga.manga, preferences)
                    // A chapter stored under another row got here from a merged source, which
                    // means the manga's own source hasn't got it. Saying where it came from is
                    // the difference between "47 is out" and "47 is out, just not where you
                    // normally read it".
                    when (val from = chapter.manga_id?.takeIf { id -> id != manga.manga.id }) {
                        null -> name
                        else -> borrowedFrom[from]?.let { source -> "$name ($source)" } ?: name
                    }
                }
                if (combined) {
                    lines.add("${manga.manga.title.chop(TITLE_MAX_LEN)} · ${chapterNames.take(2).joinToString(", ")}" + if (chapterNames.size > 2) " +${chapterNames.size - 2}" else "")
                    return@forEach
                }
                notifications.add(
                    Pair(
                        context.notification(Notifications.CHANNEL_NEW_CHAPTERS) {
                            setSmallIcon(R.drawable.ic_karasu)
                            CoverNotificationIcons.single(context, manga.manga, ICON_SIZE)
                                ?.let { setLargeIcon(it) }
                            setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
                            setContentTitle(manga.manga.title)
                            color = context.notificationColor()
                            val chaptersNames = if (chapterNames.size > MAX_CHAPTERS) {
                                "${chapterNames.take(MAX_CHAPTERS - 1).joinToString(", ")}, " +
                                    context.getString(
                                        MR.plurals.notification_and_n_more,
                                        (chapterNames.size - (MAX_CHAPTERS - 1)),
                                        (chapterNames.size - (MAX_CHAPTERS - 1)),
                                    )
                            } else {
                                chapterNames.joinToString(", ")
                            }
                            setContentText(chaptersNames)
                            setStyle(NotificationCompat.BigTextStyle().bigText(chaptersNames))
                            priority = NotificationCompat.PRIORITY_HIGH
                            setGroup(Notifications.GROUP_NEW_CHAPTERS)
                            setContentIntent(
                                NotificationReceiver.openChapterPendingActivity(
                                    context,
                                    manga.manga,
                                    chapters.first(),
                                ),
                            )
                            addAction(
                                R.drawable.ic_eye_24dp,
                                context.getString(MR.strings.mark_as_read),
                                NotificationReceiver.markAsReadPendingBroadcast(
                                    context,
                                    manga.manga,
                                    chapters,
                                    Notifications.ID_NEW_CHAPTERS,
                                ),
                            )
                            addAction(
                                R.drawable.ic_book_24dp,
                                context.getString(MR.strings.view_chapters),
                                NotificationReceiver.openChapterPendingActivity(
                                    context,
                                    manga.manga,
                                    Notifications.ID_NEW_CHAPTERS,
                                ),
                            )
                            setAutoCancel(true)
                        },
                        manga.manga.id.hashCode(),
                    ),
                )
            }
        }

        // The covers fanned out when several series have news; never while the content of
        // notifications is hidden.
        val summaryIcon = if (hidden) null else CoverNotificationIcons.fan(context, updates.keys.map { it.manga }, ICON_SIZE)

        NotificationManagerCompat.from(context).apply {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return@apply
            }
            if (combined && !hidden) {
                notify(
                    Notifications.ID_NEW_CHAPTERS,
                    context.notification(Notifications.CHANNEL_NEW_CHAPTERS) {
                        setSmallIcon(R.drawable.ic_karasu)
                        setLargeIcon(summaryIcon ?: notificationBitmap)
                        setContentTitle(context.getString(MR.plurals.notification_new_chapters_in, updates.size, updates.size))
                        setContentText(updates.keys.joinToString(", ") { it.manga.title.chop(TITLE_MAX_LEN) })
                        setStyle(
                            NotificationCompat.InboxStyle().also { inbox ->
                                lines.take(MAX_LINES).forEach(inbox::addLine)
                                if (lines.size > MAX_LINES) {
                                    inbox.setSummaryText(
                                        context.getString(MR.plurals.notification_and_n_more, lines.size - MAX_LINES, lines.size - MAX_LINES),
                                    )
                                }
                            },
                        )
                        color = context.notificationColor()
                        priority = NotificationCompat.PRIORITY_HIGH
                        setContentIntent(getNotificationIntent())
                        setAutoCancel(true)
                    },
                )
                return@apply
            }
            notify(
                Notifications.ID_NEW_CHAPTERS,
                context.notification(Notifications.CHANNEL_NEW_CHAPTERS) {
                    setSmallIcon(R.drawable.ic_karasu)
                    setLargeIcon(summaryIcon ?: notificationBitmap)
                    setContentTitle(context.getString(MR.strings.new_chapters_found))
                    color = context.notificationColor()
                    if (updates.size > 1) {
                        setContentText(
                            context.getString(
                                MR.plurals.for_n_titles,
                                updates.size,
                                updates.size,
                            ),
                        )
                        if (!preferences.hideNotificationContent().get()) {
                            setStyle(
                                NotificationCompat.BigTextStyle()
                                    .bigText(
                                        updates.keys.joinToString("\n") {
                                            it.manga.title.chop(45)
                                        },
                                    ),
                            )
                        }
                    } else if (!preferences.hideNotificationContent().get()) {
                        setContentText(updates.keys.first().manga.title.chop(45))
                    }
                    priority = NotificationCompat.PRIORITY_HIGH
                    setGroup(Notifications.GROUP_NEW_CHAPTERS)
                    setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
                    setGroupSummary(true)
                    setContentIntent(getNotificationIntent())
                    setAutoCancel(true)
                },
            )

            notifications.forEach {
                notify(it.second, it.first)
            }
        }
    }

    fun showQueueSizeWarningNotification() {
        val notification = context.notificationBuilder(Notifications.CHANNEL_LIBRARY_PROGRESS) {
            setContentTitle(context.getString(MR.strings.warning))
            setSmallIcon(R.drawable.ic_warning_white_24dp)
            setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(MR.strings.notification_size_warning)))
            setContentIntent(NotificationHandler.openUrl(context, HELP_WARNING_URL))
            setTimeoutAfter(30000)
        }
            .build()

        context.notificationManager.notify(
            Notifications.ID_LIBRARY_SIZE_WARNING,
            notification,
        )
    }

    /**
     * Cancels the progress notification.
     */
    fun cancelProgressNotification() {
        context.notificationManager.cancel(Notifications.ID_LIBRARY_PROGRESS)
    }

    /**
     * Returns an intent to open the main activity.
     */
    private fun getNotificationIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            action = MainActivity.SHORTCUT_RECENTLY_UPDATED
        }
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        private const val PROGRESS_INTERVAL_MS = 200L
        private const val MAX_CHAPTERS = 5
        private const val TITLE_MAX_LEN = 45
        private const val MAX_LINES = 6
        private const val ICON_SIZE = 192
        const val HELP_SKIPPED_URL = "https://tachiyomi.org/docs/faq/library#why-is-global-update-skipping-entries"
        const val HELP_WARNING_URL = "https://tachiyomi.org/docs/faq/library#why-am-i-warned-about-large-bulk-updates-and-downloads"
    }
}
