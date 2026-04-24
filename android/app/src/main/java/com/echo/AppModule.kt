package com.echo

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.echo.data.db.EchoDatabase
import com.echo.data.db.MessageDao
import com.echo.data.db.SessionDao
import com.echo.network.EchoApiClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@HiltAndroidApp
class EchoApp : Application()

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext ctx: Context): EchoDatabase =
        Room.databaseBuilder(ctx, EchoDatabase::class.java, "echo.db").build()

    @Provides fun provideSessionDao(db: EchoDatabase): SessionDao = db.sessionDao()
    @Provides fun provideMessageDao(db: EchoDatabase): MessageDao = db.messageDao()

    @Provides @Singleton
    fun provideApiClient(@ApplicationContext ctx: Context): EchoApiClient {
        val prefs = ctx.getSharedPreferences("echo_prefs", Context.MODE_PRIVATE)
        return EchoApiClient {
            prefs.getString("backend_url", "http://10.0.2.2:8000") ?: "http://10.0.2.2:8000"
        }
    }
}
