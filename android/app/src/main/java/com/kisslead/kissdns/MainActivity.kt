package com.kisslead.kissdns

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val vpnPermission = 7001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 60, 40, 40)
            setBackgroundColor(android.graphics.Color.rgb(12, 18, 29))
        }
        val title = TextView(this).apply {
            text = "KISS DNS"
            textSize = 30f
            setTextColor(android.graphics.Color.rgb(55, 210, 160))
        }
        status = TextView(this).apply {
            text = "DNS protection is OFF\nEarly test build — IPv4 UDP DNS only."
            textSize = 16f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(0, 28, 0, 28)
        }
        val start = Button(this).apply {
            text = "Enable DNS protection"
            setOnClickListener { requestVpn() }
        }
        val stop = Button(this).apply {
            text = "Stop protection"
            setOnClickListener {
                startService(Intent(this@MainActivity, KissDnsVpnService::class.java).setAction(KissDnsVpnService.ACTION_STOP))
                status.text = "DNS protection stopped."
            }
        }
        layout.addView(title); layout.addView(status); layout.addView(start); layout.addView(stop)
        setContentView(layout)
    }

    private fun requestVpn() {
        val intent = VpnService.prepare(this)
        if (intent != null) startActivityForResult(intent, vpnPermission)
        else startVpn()
    }

    @Deprecated("Activity result API retained for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == vpnPermission && resultCode == RESULT_OK) startVpn()
        else if (requestCode == vpnPermission) status.text = "VPN permission was not granted."
    }

    private fun startVpn() {
        val intent = Intent(this, KissDnsVpnService::class.java).setAction(KissDnsVpnService.ACTION_START)
        startForegroundService(intent)
        status.text = "Starting KISS DNS…"
    }
}
