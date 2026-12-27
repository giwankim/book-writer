package waybill.spring

import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.cache.CacheManager
import org.springframework.cache.caffeine.CaffeineCacheManager
import org.springframework.cache.concurrent.ConcurrentMapCacheManager
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class CacheConfiguration(private val waybill: WaybillProperties) {
    @Bean
    fun cacheManager(): CacheManager =
        if (waybill.since("1.3")) {
            CaffeineCacheManager().apply {
                setCaffeine(Caffeine.newBuilder().maximumSize(10_000))
            }
        } else {
            ConcurrentMapCacheManager()
        }
}
