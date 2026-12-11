package goods.pocket.app.data.di

import goods.pocket.app.data.DatabaseDriverFactory
import goods.pocket.app.data.notification.AndroidNotificationGateway
import goods.pocket.app.domain.notification.NotificationGateway
import kotlinx.coroutines.CoroutineDispatcher
import org.koin.core.annotation.Module
import org.koin.core.annotation.Single

@Module
actual class PlatformDataModule {
    @Single
    actual fun databaseDriverFactory(): DatabaseDriverFactory = DatabaseDriverFactory()

    actual fun notificationGateway(dispatcher: CoroutineDispatcher): NotificationGateway =
        AndroidNotificationGateway(dispatcher)
}
