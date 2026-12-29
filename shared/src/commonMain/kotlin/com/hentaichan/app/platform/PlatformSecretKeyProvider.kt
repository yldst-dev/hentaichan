package com.hentaichan.app.platform

import javax.crypto.SecretKey

expect fun loadOrCreatePlatformSecretKey(alias: String): SecretKey?
