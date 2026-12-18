package eg.seero.feature.settings.model

import kotlinx.serialization.Serializable

/**
 * openapi `AppConfig` (`getAppConfig`, MU-B1): the versions the server serves for one platform. [minVersion]: below it
 * the app is refused (426); [latestVersion]: below it the update is offered once; [storeUrl]: the platform's store page.
 * Each null when the server sets none.
 */
@Serializable
internal data class AppConfigDto(
    val platform: String,
    val minVersion: String? = null,
    val latestVersion: String? = null,
    val storeUrl: String? = null,
)
