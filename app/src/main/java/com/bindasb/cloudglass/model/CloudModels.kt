package com.bindasb.cloudglass.model

enum class CloudProviderType(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val accentHex: Long,
    val authHint: String,
    val oauthUrl: String
) {
    GOOGLE_DRIVE(
        id = "gdrive",
        displayName = "Google Drive",
        subtitle = "Native Drive API v3",
        accentHex = 0xFF34A853,
        authHint = "Paste your Google Drive OAuth2 Access Token (tap Get Token to open Google OAuth Playground in Chrome)",
        oauthUrl = "https://developers.google.com/oauthplayground/"
    ),
    ONEDRIVE(
        id = "onedrive",
        displayName = "Microsoft OneDrive",
        subtitle = "Native Microsoft Graph API",
        accentHex = 0xFF0078D4,
        authHint = "Paste your Microsoft Graph Access Token (tap Get Token to open Graph Explorer)",
        oauthUrl = "https://developer.microsoft.com/en-us/graph/graph-explorer"
    ),
    DROPBOX(
        id = "dropbox",
        displayName = "Dropbox",
        subtitle = "Native Dropbox API v2",
        accentHex = 0xFF0061FF,
        authHint = "Paste your Dropbox Access Token from Dropbox App Console",
        oauthUrl = "https://www.dropbox.com/developers/apps"
    ),
    WEBDAV(
        id = "webdav",
        displayName = "WebDAV / Nextcloud",
        subtitle = "Nextcloud, Koofr, pCloud, rclone",
        accentHex = 0xFF8B5CF6,
        authHint = "Enter your WebDAV Server URL, Username, and Password",
        oauthUrl = ""
    ),
    MEGA(
        id = "mega",
        displayName = "MEGA Cloud",
        subtitle = "Native MEGA Session API",
        accentHex = 0xFFD9272E,
        authHint = "Paste your MEGA Session ID (or use WebDAV with rclone for full MEGA read/write)",
        oauthUrl = "https://mega.nz/login"
    )
}

data class CloudAccountConfig(
    val type: CloudProviderType,
    val isConnected: Boolean = false,
    val email: String = "",
    val password: String = "",
    val accessToken: String = "",
    val endpointUrl: String = ""
)
