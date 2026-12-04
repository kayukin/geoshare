package page.ooooo.geoshare.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import page.ooooo.geoshare.data.CachedConversion
import page.ooooo.geoshare.data.ConversionCacheRepository
import page.ooooo.geoshare.data.DefaultConversionCacheRepository
import page.ooooo.geoshare.data.geo.Points
import page.ooooo.geoshare.data.inputs.Input
import page.ooooo.geoshare.data.inputs.MatchedInput
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ConversionCacheRepositoryModule {
    @Singleton
    @Binds
    abstract fun bindConversionCacheRepository(
        conversionCacheRepository: DefaultConversionCacheRepository,
    ): ConversionCacheRepository
}

class FakeConversionCacheRepository : ConversionCacheRepository {
    val entries: MutableMap<String, CachedConversion> = mutableMapOf()

    override suspend fun get(source: String, inputs: List<Input>): CachedConversion? = entries[source]

    override suspend fun put(source: String, matchedInput: MatchedInput<*>, points: Points) {
        entries[source] = CachedConversion(matchedInput, points)
    }

    override suspend fun clear() {
        entries.clear()
    }
}
