package com.hazia.factotum.data

import java.io.IOException

/** An I/O error (a folder deleted, a drive unplugged) or a security error (a SAF grant revoked). */
internal actual fun Exception.isUnreachableFolder(): Boolean = this is IOException || this is SecurityException
