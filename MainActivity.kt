package com.example.inkasoidocr

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        val btnPermCamera = Button(this).apply { text = "1. Atļaut Kameru" }
        val btnPermOverlay = Button(this).apply { text = "2. Atļaut peldošo logu" }
        val btnPermAccess = Button(this).apply { text = "3. Ieslēgt automātisko ievadi (Accessibility)" }
        val btnStart = Button(this).apply { text = "4. PALAIST PELDOŠO POGU" }

        layout.addView(btnPermCamera)
        layout.addView(btnPermOverlay)
        layout.addView(btnPermAccess)
        layout.addView(btnStart)
        setContentView(layout)

        btnPermCamera.setOnClickListener {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 100)
        }

        btnPermOverlay.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(intent)
            } else {
                Toast.makeText(this, "Jau atļauts!", Toast.LENGTH_SHORT).show()
            }
        }

        btnPermAccess.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnStart.setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                startService(Intent(this, FloatingButtonService::class.java))
                Toast.makeText(this, "Poga aktīva! Atver Inkasoid.", Toast.LENGTH_SHORT).show()
                finish()
            } else {
                Toast.makeText(this, "Vispirms izpildi 2. soli!", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
