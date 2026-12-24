package com.amitdevstudio.dlora.download

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.amitdevstudio.dlora.data.Settings
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import java.io.IOException

/**
 * Boost mode: while the phone is on Wi-Fi, some parts of a download also come over mobile data, so the two speeds add
 * up. Mobile data is asked for only while downloads run and given back after. Boost stays off on roaming, with a VPN
 * or a proxy, with Data Saver or battery saver on, when the phone is hot, with "Wi-Fi only", when not charging (if
 * chosen), and once today's mobile data limit is used. Signed-in downloads never use it (see DownloadManager).
 */
class Boost(private val context: Context, private val settings: Settings, private val stats: Stats, private val base: () -> OkHttpClient) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    /** Mobile data Boost used today, for its own daily limit. */
    val usage = Usage(context, "boost_usage")

    @Volatile private var client: OkHttpClient? = null
    @Volatile private var roaming = false
    private var callback: ConnectivityManager.NetworkCallback? = null

    /** The mobile-data client for the next part, or null when Boost may not be used right now. */
    fun client(): OkHttpClient? = client?.takeIf { settings.boost && !roaming && usable() && usage.underCap(settings.boostCapMb) }

    /** Downloads are running ([on]) or not: mobile data is asked for, or given back. */
    @Synchronized fun want(on: Boolean) {
        val need = on && settings.boost && usable()
        if (need && callback == null) request()
        if (!need && callback != null) release()
    }

    private fun request() {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                client = base().newBuilder()
                    .socketFactory(network.socketFactory)
                    .dns(object : Dns { override fun lookup(hostname: String) = network.getAllByName(hostname).toList() })
                    .addNetworkInterceptor(counter)
                    .build()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                roaming = Build.VERSION.SDK_INT >= 28 && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)
            }

            override fun onLost(network: Network) {
                client = null
            }
        }
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        runCatching { cm.requestNetwork(request, cb) }.onSuccess { callback = cb }
            .onFailure { android.util.Log.w("Dlora", "boost: no mobile data ($it)") }
    }

    private fun release() {
        callback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        callback = null
        client = null
    }

    /** The phone's main connection is Wi-Fi and nothing asks to save data, battery or heat. */
    private fun usable(): Boolean {
        if (settings.wifiOnly || NetConfig.proxy(settings) != null) return false
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) } ?: return false
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return false
        if (cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED) return false
        val power = context.getSystemService(PowerManager::class.java)
        if (power.isPowerSaveMode) return false
        if (Build.VERSION.SDK_INT >= 29 && power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) return false
        if (settings.boostChargingOnly && !charging()) return false
        return true
    }

    private fun charging(): Boolean {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    /** Counts what comes in over mobile data; past today's limit the part stops (and goes on over Wi-Fi). */
    private val counter = Interceptor { chain ->
        val r = chain.proceed(chain.request())
        r.newBuilder().body(CountingBody(r.body) { n ->
            usage.add(n)
            stats.mobile(n)
            if (!usage.underCap(settings.boostCapMb)) throw IOException("mobile data limit for Boost reached")
        }).build()
    }

    private class CountingBody(private val body: ResponseBody, private val onRead: (Long) -> Unit) : ResponseBody() {
        private val counted: BufferedSource by lazy {
            object : ForwardingSource(body.source()) {
                override fun read(sink: Buffer, byteCount: Long): Long = super.read(sink, byteCount).also { if (it > 0) onRead(it) }
            }.buffer()
        }

        override fun contentType(): MediaType? = body.contentType()
        override fun contentLength(): Long = body.contentLength()
        override fun source(): BufferedSource = counted
    }
}
