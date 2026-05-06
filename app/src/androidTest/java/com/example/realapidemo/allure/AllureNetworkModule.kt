package com.example.realapidemo.allure

import com.example.realapidemo.di.NetworkModule
import com.example.realapidemo.network.RealApiInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import javax.inject.Singleton

/**
 * Test-only Hilt module that REPLACES the production [NetworkModule]'s OkHttpClient
 * provider. The replacement adds [AllureOkHttpInterceptor] in addition to all
 * the production interceptors so every HTTP call shows up as a step in Allure.
 *
 * Production code never knows Allure exists.
 */
@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [NetworkModule::class]
)
object AllureNetworkModule {

    private const val BASE_URL = "https://testmylogin.free.beeceptor.com/"

    @Provides @Singleton
    fun provideMoshi(): com.squareup.moshi.Moshi = com.squareup.moshi.Moshi.Builder()
        .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
        .build()

    @Provides @Singleton
    fun provideDispatcher(): Dispatcher = Dispatcher()

    @Provides @Singleton
    fun provideLoggingInterceptor(): HttpLoggingInterceptor =
        HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }

    @Provides @Singleton
    fun provideAllureInterceptor(): AllureOkHttpInterceptor = AllureOkHttpInterceptor()

    @Provides @Singleton
    fun provideOkHttpClient(
        dispatcher: Dispatcher,
        captureInterceptor: RealApiInterceptor,
        allureInterceptor: AllureOkHttpInterceptor,
        logging: HttpLoggingInterceptor
    ): OkHttpClient = OkHttpClient.Builder()
        .dispatcher(dispatcher)
        .addInterceptor(captureInterceptor)
        .addInterceptor(allureInterceptor)
        .addInterceptor(logging)
        .build()

    @Provides @Singleton
    fun provideRetrofit(
        client: OkHttpClient,
        moshi: com.squareup.moshi.Moshi
    ): retrofit2.Retrofit = retrofit2.Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .addConverterFactory(retrofit2.converter.moshi.MoshiConverterFactory.create(moshi))
        .build()

    @Provides @Singleton
    fun provideAuthApi(retrofit: retrofit2.Retrofit): com.example.realapidemo.data.AuthApi =
        retrofit.create(com.example.realapidemo.data.AuthApi::class.java)
}
