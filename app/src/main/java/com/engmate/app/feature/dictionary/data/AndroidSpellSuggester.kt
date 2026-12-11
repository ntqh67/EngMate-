package com.engmate.app.feature.dictionary.data

import android.content.Context
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import com.engmate.app.feature.dictionary.domain.SpellSuggester
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Typo fixes from the phone's spell checker (usually provided by the keyboard, e.g. Gboard).
 * Returns nothing when the phone has no spell checker, it is turned off, or it does not answer in time;
 * search then falls back to the bundled word list.
 */
class AndroidSpellSuggester @Inject constructor(@ApplicationContext private val context: Context) : SpellSuggester {
    override suspend fun suggest(word: String): List<String> = runCatching {
        // The session delivers results on the Looper of the thread that created it.
        withContext(Dispatchers.Main) { withTimeoutOrNull(TIMEOUT_MS) { ask(word) } }
    }.getOrNull().orEmpty()

    @Suppress("DEPRECATION") // the replacement builder API needs Android 12; minSdk is 26
    private suspend fun ask(word: String): List<String> = suspendCancellableCoroutine { cont ->
        val manager = context.getSystemService(TextServicesManager::class.java)
        var session: SpellCheckerSession? = null
        fun finish(found: List<String>) { session?.close(); if (cont.isActive) cont.resume(found) }
        fun read(info: SuggestionsInfo) = (0 until info.suggestionsCount).map(info::getSuggestionAt)
        val listener = object : SpellCheckerSession.SpellCheckerSessionListener {
            override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) = finish(results.orEmpty().flatMap(::read))
            override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) =
                finish(results.orEmpty().flatMap { s -> (0 until s.suggestionsCount).flatMap { read(s.getSuggestionsInfoAt(it)) } })
        }
        // English on purpose, whatever the keyboard language is (learners often type with a Vietnamese keyboard).
        session = manager?.newSpellCheckerSession(null, Locale.US, listener, false)
        if (session == null) { finish(emptyList()); return@suspendCancellableCoroutine }
        cont.invokeOnCancellation { session.close() }
        session.getSentenceSuggestions(arrayOf(TextInfo(word)), MAX_SUGGESTIONS)
    }

    private companion object {
        const val TIMEOUT_MS = 800L
        const val MAX_SUGGESTIONS = 5
    }
}
