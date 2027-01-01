/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.media3.datasource

import java.io.IOException

interface DataSource

class DataSpec

interface TransferListener {
    fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean)
    fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean)
    fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean)
    fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int)
}

class HttpDataSource {
    class InvalidResponseCodeException(val responseCode: Int) : IOException("HTTP $responseCode")
}
