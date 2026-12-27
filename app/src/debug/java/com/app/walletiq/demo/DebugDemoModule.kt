package com.app.walletiq.demo

import com.app.walletiq.core.demo.DemoDataSeeder
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Fills the optional [DemoDataSeeder] binding in debug builds only; release has no such module. */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class DebugDemoModule {
    @Binds abstract fun seeder(impl: DebugDemoDataSeeder): DemoDataSeeder
}
