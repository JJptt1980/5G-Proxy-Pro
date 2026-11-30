package com.tokyoxpa3.androidproxy

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log

/**
 * 快速設定方塊「5G Pro」（只有 GW 版）：點一下開、再點一下關，亮起＝運行中。
 * 啟動用上次的埠號（proxy_port），跟開機自動啟動一樣。
 */
class ProTileService : TileService() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onTileAdded() {
        super.onTileAdded()
        updateTile()
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, Socks5ProxyService::class.java)
        try {
            if (isOn()) {
                Log.i(TAG, "Tile: stop proxy")
                startService(intent.setAction(Socks5ProxyService.ACTION_STOP_PROXY))
            } else {
                val port = getSharedPreferences("proxy_config", Context.MODE_PRIVATE)
                    .getString("proxy_port", "1080")?.toIntOrNull() ?: 1080
                Log.i(TAG, "Tile: start proxy port=$port")
                startForegroundService(
                    intent.setAction(Socks5ProxyService.ACTION_START_PROXY)
                        .putExtra(Socks5ProxyService.EXTRA_PORT, port)
                )
            }
        } catch (e: Exception) {
            // 系統不讓背景啟動前景服務（某些 ROM／剛更新完）時，改打開 App 讓使用者按。
            Log.e(TAG, "Tile: toggle failed, opening app: ${e.message}")
            openApp()
        }
        // 服務啟停要一點時間，晚一下再更新方塊狀態。
        handler.postDelayed({ updateTile() }, 800)
        handler.postDelayed({ updateTile() }, 2500)
    }

    private fun openApp() {
        val i = Intent(this, DebugActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(i)
        }
    }

    /** 啟動中、運行中、暫停、重建中、等熱點都算「開著」：點一下是關。 */
    private fun isOn() = Socks5ProxyService.isServiceRunning ||
        Socks5ProxyService.currentStatus in ON_STATES

    private fun updateTile() {
        val tile = qsTile ?: return
        val on = isOn()
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "5G Pro"
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = if (on) "運行中" else "已停止"
        tile.updateTile()
    }

    companion object {
        private const val TAG = "ProTile"
        private val ON_STATES = setOf(
            Socks5ProxyService.ProxyStatus.STARTING, Socks5ProxyService.ProxyStatus.RUNNING,
            Socks5ProxyService.ProxyStatus.PAUSED, Socks5ProxyService.ProxyStatus.RESTARTING,
            Socks5ProxyService.ProxyStatus.WAITING_HOTSPOT,
        )
    }
}
