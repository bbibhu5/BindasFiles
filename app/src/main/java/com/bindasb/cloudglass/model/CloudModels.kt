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
        subtitle = "Sign in with Google Email & Password",
        accentHex = 0xFF34A853,
        authHint = "Sign in with your Google email & password (or app password / token)",
        oauthUrl = "https://accounts.google.com"
    ),
    ONEDRIVE(
        id = "onedrive",
        displayName = "Microsoft OneDrive",
        subtitle = "Sign in with Microsoft Email & Password",
        accentHex = 0xFF0078D4,
        authHint = "Sign in with your Microsoft account email & password",
        oauthUrl = "https://login.live.com"
    ),
    DROPBOX(
        id = "dropbox",
        displayName = "Dropbox",
        subtitle = "Sign in with Dropbox Email & Password",
        accentHex = 0xFF0061FF,
        authHint = "Sign in with your Dropbox email & password",
        oauthUrl = "https://www.dropbox.com/login"
    ),
    MEGA(
        id = "mega",
        displayName = "MEGA Cloud",
        subtitle = "Sign in with MEGA Email & Password",
        accentHex = 0xFFD9272E,
        authHint = "Sign in with your MEGA account email & password",
        oauthUrl = "https://mega.nz/login"
    ),
    WEBDAV(
        id = "webdav",
        displayName = "WebDAV / Nextcloud",
        subtitle = "Nextcloud, Koofr, pCloud, Box, Yandex",
        accentHex = 0xFF8B5CF6,
        authHint = "Enter your WebDAV server URL, email/username, and password",
        oauthUrl = ""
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
