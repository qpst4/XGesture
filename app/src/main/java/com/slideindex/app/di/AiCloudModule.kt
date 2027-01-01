package com.slideindex.app.di

import com.slideindex.app.ai.AiGatewayCloudClient
import com.slideindex.app.common.llm.CloudAiClient
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AiCloudModule {
    @Binds
    @Singleton
    abstract fun bindCloudAiClient(impl: AiGatewayCloudClient): CloudAiClient
}
