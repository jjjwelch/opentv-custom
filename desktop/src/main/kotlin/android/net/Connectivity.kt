/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.net

/** Java can't say what a PC is connected through, so the shared code is told "nothing known". */
interface ConnectivityManager {
    val activeNetwork: Any?
    fun getNetworkCapabilities(network: Any?): NetworkCapabilities?
}

interface NetworkCapabilities {
    fun hasTransport(transport: Int): Boolean
    fun hasCapability(capability: Int): Boolean

    companion object {
        const val TRANSPORT_CELLULAR = 0
        const val TRANSPORT_WIFI = 1
        const val TRANSPORT_ETHERNET = 3
        const val TRANSPORT_VPN = 4
        const val NET_CAPABILITY_INTERNET = 12
    }
}
