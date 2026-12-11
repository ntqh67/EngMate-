package com.engmate.app.di
import com.engmate.app.core.sync.ContentSync
import com.engmate.app.core.sync.HandbookGuard
import com.engmate.app.core.sync.SyncRefresher
import com.engmate.app.feature.grammar.domain.GrammarRepository
import com.engmate.app.feature.quiz.domain.QuestionRepository
import com.engmate.app.sync.FirestoreContentSync
import com.engmate.app.sync.SyncedGrammarRepository
import com.engmate.app.sync.SyncedQuestionRepository
import com.engmate.app.sync.UserDataSync
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Live: grammar lessons and questions are managed in Cloud Firestore and mirrored into Room. */
@Module @InstallIn(SingletonComponent::class)
abstract class ContentModule {
    @Binds @Singleton abstract fun grammar(implementation: SyncedGrammarRepository): GrammarRepository
    @Binds @Singleton abstract fun questions(implementation: SyncedQuestionRepository): QuestionRepository
    @Binds @Singleton abstract fun adminTopics(implementation: com.engmate.app.sync.SyncedAdminTopicRepository): com.engmate.app.feature.admin.domain.AdminTopicRepository
    @Binds @Singleton abstract fun leaderboard(implementation: com.engmate.app.sync.FirestoreLeaderboard): com.engmate.app.feature.progress.domain.LeaderboardRepository
    @Binds @Singleton abstract fun sync(implementation: FirestoreContentSync): ContentSync
    @Binds @Singleton abstract fun refresher(implementation: UserDataSync): SyncRefresher
    @Binds @Singleton abstract fun handbookGuard(implementation: UserDataSync): HandbookGuard
}
