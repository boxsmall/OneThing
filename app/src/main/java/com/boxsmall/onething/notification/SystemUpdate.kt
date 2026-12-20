package com.boxsmall.onething.notification

import kotlinx.coroutines.CancellationException

// System services and third-party launchers can fail independently. Keep failed
// side effects from crashing a broadcast or marking an unposted reminder successful.
internal inline fun <T> systemUpdate(block: () -> T): T? = try {
    block()
} catch (cancel: CancellationException) {
    throw cancel
} catch (_: Exception) {
    null
}
