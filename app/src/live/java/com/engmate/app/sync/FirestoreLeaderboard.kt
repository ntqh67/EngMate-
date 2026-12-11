package com.engmate.app.sync

import android.util.Log
import com.engmate.app.feature.auth.domain.UserSession
import com.engmate.app.feature.profile.domain.ProfileRepository
import com.engmate.app.feature.progress.data.local.StudyDao
import com.engmate.app.feature.progress.domain.*
import com.google.firebase.firestore.Query
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * Firestore layout: leaderboard/{week id, e.g. "2026-W50"}/entries/{uid}  name, xp, updatedAt
 *
 * Each device writes only its own learner's entry (the rules check the uid); XP is the sum of this week's daily
 * study stats, so it already counts quizzes, flashcards and lessons the way the progress screen does.
 */
@Singleton
class FirestoreLeaderboard @Inject constructor(
    private val remote: FirestoreContent,
    private val session: UserSession,
    private val study: StudyDao,
    private val profiles: ProfileRepository,
    private val clock: Clock,
) : LeaderboardRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val started = AtomicBoolean(false)

    private fun today(): LocalDate = LocalDate.now(clock.withZone(ZoneId.systemDefault()))

    private fun entries(week: StudyWeek) = remote.firestore?.collection(COLLECTION)?.document(week.id)?.collection(ENTRIES)

    /** The learner's entry for the current week, recomputed whenever their stats or name change. */
    private fun mine(uid: String): Flow<Pair<StudyWeek, LeaderboardEntry>> =
        combine(study.observeAllStats(uid), profiles.observe(uid).map { it?.displayName }) { stats, name ->
            val week = StudyWeek.of(today())
            val xp = stats.filter { runCatching { LocalDate.parse(it.studyDate) }.getOrNull()?.let { d -> d in week.start..week.end } == true }
                .sumOf { it.xpEarned }
            week to LeaderboardEntry(uid, name?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_NAME, xp)
        }.distinctUntilChanged()

    /** Keeps the signed-in learner's weekly entry up to date for the lifetime of the process. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            session.user.map { it?.uid }.distinctUntilChanged().flatMapLatest { uid -> if (uid == null) emptyFlow() else mine(uid) }
                .collect { (week, me) ->
                    if (me.xp == 0L) return@collect
                    entries(week)?.document(me.uid)?.set(mapOf("name" to me.name.take(50), "xp" to me.xp, "updatedAt" to clock.millis()))
                        ?.addOnFailureListener { Log.w(FirestoreContent.TAG, "Leaderboard write failed", it) }
                }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observe(uid: String): Flow<LeaderboardData> = mine(uid).flatMapLatest { (week, me) ->
        val ref = entries(week) ?: throw IllegalStateException("Chưa cấu hình Firebase cho ứng dụng.")
        ref.orderBy("xp", Query.Direction.DESCENDING).limit(LeaderboardRanking.TOP.toLong()).snapshotFlow().map { snap ->
            val others = snap.documents.mapNotNull { d ->
                val name = d.getString("name") ?: return@mapNotNull null
                LeaderboardEntry(d.id, name, d.getLong("xp") ?: 0L)
            }.filter { it.uid != uid }
            // The local XP is the freshest for the learner themself.
            val (top, rank) = LeaderboardRanking.rank(others + me, uid)
            LeaderboardData(week, top, rank)
        }
    }

    private companion object {
        const val COLLECTION = "leaderboard"
        const val ENTRIES = "entries"
        const val DEFAULT_NAME = "Người học"
    }
}
