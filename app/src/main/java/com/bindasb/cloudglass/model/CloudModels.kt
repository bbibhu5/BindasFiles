package com.bindasb.cloudglass.model

enum class CloudProviderType(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val accentHex: Long,
    val authHint: String
) {
    GOOGLE_DRIVE(
        id = "gdrive",
        displayName = "Google Drive",
        subtitle = "REST API v3 · OAuth2 Bearer Token",
        accentHex = 0xFF34A853,
        authHint = "Paste Google OAuth2 Access Token (from OAuth Playground or Google Cloud Console)"
    ),
    ONEDRIVE(
        id = "onedrive",
        displayName = "Microsoft OneDrive",
        subtitle = "Microsoft Graph API v1.0",
        accentHex = 0xFF0078D4,
        authHint = "Paste Microsoft Graph OAuth2 Access Token"
    ),
    DROPBOX(
        id = "dropbox",
        displayName = "Dropbox",
        subtitle = "Dropbox API v2",
        accentHex = 0xFF0061FF,
        authHint = "Paste Dropbox App Access Token (App Console -> Generate)"
    ),
    MEGA(
        id = "mega",
        displayName = "MEGA Cloud",
        subtitle = "MEGA Session / API Gateway",
        accentHex = 0xFFD9272E,
        authHint = "Enter MEGA Session ID (sid) or Gateway Token"
    ),
    WEBDAV(
        id = "webdav",
        displayName = "WebDAV / Nextcloud / Koofr",
        subtitle = "Universal WebDAV (Nextcloud, pCloud, Box, Yandex)",
        accentHex = 0xFF8B5CF6,
        authHint = "Enter WebDAV Server URL + Username & App Password"
    )
}

data class CloudAccountConfig(
    val type: CloudProviderType,
    val isConnected: Boolean = false,
    val accessToken: String = "",
    val endpointUrl: String = "",
    val username: String = "",
    val password: String = ""
)
