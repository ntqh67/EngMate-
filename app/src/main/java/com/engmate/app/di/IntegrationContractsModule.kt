package com.engmate.app.di

import com.engmate.app.core.contracts.ProgressRecorder
import com.engmate.app.core.contracts.TopicLookup
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Contracts between features. See docs/integration-dong.md. */
@Module @InstallIn(SingletonComponent::class)
object IntegrationContractsModule {
    @Provides @Singleton fun progressRecorder(study: com.engmate.app.feature.progress.data.local.StudyDao): ProgressRecorder =
        com.engmate.app.feature.progress.data.RoomProgressRecorder(study)

    // Read-only view of the vocabulary topics through WordRepository (topic quizzes, question bank, history titles).
    @Provides @Singleton fun topicLookup(words: com.engmate.app.feature.vocabulary.domain.WordRepository): TopicLookup =
        com.engmate.app.feature.quiz.data.VocabularyTopicLookup(words)
}
