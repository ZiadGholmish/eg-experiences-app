package eg.seero.core.network.version

/**
 * This build's platform as the contract names it (openapi `AppPlatform`, MU-B1): `android` or `ios`, lowercase. Sent as
 * `X-App-Platform` and asked for in `getAppConfig`. Not `devicePlatform` (`ANDROID`/`IOS`), which is `registerDevice`'s.
 */
expect val appPlatform: String
