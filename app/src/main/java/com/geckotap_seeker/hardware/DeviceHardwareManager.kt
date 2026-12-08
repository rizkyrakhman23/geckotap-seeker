package com.geckotap_seeker.hardware

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix

/**
 * Phone-only hardware, safe from Android 11 (API 30, Infinix Hot 11 NFC)
 * to Android 15 (Seeker). Every method is null-safe and never throws:
 * a missing vibrator / NFC adapter / camera simply degrades gracefully.
 */
class DeviceHardwareManager(private val context: Context) {

    // ------------------------------------------------------------------
    // Haptics — VibratorManager on API 31+, legacy Vibrator below
    // ------------------------------------------------------------------
    private fun vibrator(): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    private fun vibrate(pattern: LongArray, amplitudes: IntArray? = null) {
        try {
            val v = vibrator() ?: return
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (amplitudes != null) {
                    VibrationEffect.createWaveform(pattern, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(pattern, -1)
                }
                v.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(pattern, -1)
            }
        } catch (_: Exception) {
            // Haptics must never crash the app.
        }
    }

    /** Short double-buzz for a DANGER audit. */
    fun vibrateDanger() = vibrate(longArrayOf(0, 180, 90, 180, 90, 320))

    /** Rising success buzz for a verified / signed action. */
    fun vibrateSuccess() = vibrate(longArrayOf(0, 60, 60, 120))

    /** Single light tick for taps / scan lock-on. */
    fun vibrateTick() = vibrate(longArrayOf(0, 25))

    // ------------------------------------------------------------------
    // Notifications — high-importance channel, created on startup
    // ------------------------------------------------------------------
    fun showAlertNotification(title: String, body: String) {
        try {
            createNotificationChannel(context)
            val intent = Intent(context, Class.forName("com.geckotap_seeker.MainActivity")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("geckotap_tab", 2) // open Pocket Radar
            }
            val pending = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = android.app.Notification.Builder(context, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(body)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(android.app.Notification.PRIORITY_HIGH)
                .build()
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(System.currentTimeMillis().toInt(), notification)
        } catch (_: Exception) {
            // Notifications are best-effort; never crash the app.
        }
    }

    // ------------------------------------------------------------------
    // QR — ZXing Solana Pay bitmap (black on white, quiet zone included)
    // ------------------------------------------------------------------
    fun createQrBitmap(content: String, size: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8")
            val matrix: BitMatrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
                }
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    // ------------------------------------------------------------------
    // NFC — null-safe adapter, NDEF URI read / write
    // ------------------------------------------------------------------
    fun hasNfc(): Boolean = try {
        NfcAdapter.getDefaultAdapter(context) != null
    } catch (_: Exception) {
        false
    }

    fun isNfcEnabled(): Boolean = try {
        NfcAdapter.getDefaultAdapter(context)?.isEnabled == true
    } catch (_: Exception) {
        false
    }

    fun buildNdefMessage(uri: String): NdefMessage? = try {
        NdefMessage(arrayOf(NdefRecord.createUri(uri)))
    } catch (_: Exception) {
        null
    }

    /** Extract a hardware NFC Tag safely across Android 8 (API 26) through Android 15+ (API 35+). */
    fun extractTag(intent: Intent?): Tag? {
        if (intent == null) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG) as? Tag
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Read a Solana Pay URI from an NDEF-discovered intent, or null. */
    fun readNdefUri(intent: Intent?): String? {
        if (intent == null) return null
        return try {
            val raw: Array<out Any>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
            }
            if (raw == null) return null
            for (msg in raw) {
                val ndef = msg as? NdefMessage ?: continue
                for (record in ndef.records) {
                    val payload = record.payload ?: continue
                    val text = if (payload.isNotEmpty()) {
                        String(payload, 1, payload.size - 1, Charsets.UTF_8)
                    } else ""
                    val prefix = URI_PREFIXES.getOrNull(payload.firstOrNull()?.toInt() ?: 0) ?: ""
                    val uri = prefix + text
                    if (uri.startsWith("solana:")) return uri
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    /** Write a Solana Pay URI to a tapped tag. Returns a human status string. */
    fun writeNfcUri(tag: Tag?, uri: String): String {
        if (tag == null) return "No NFC tag detected — hold the phone to the tag and try again."
        return try {
            val ndef = Ndef.get(tag) ?: return "Tag does not support NDEF."
            val message = buildNdefMessage(uri) ?: return "Could not build NFC message."
            ndef.connect()
            try {
                if (!ndef.isWritable) return "Tag is read-only."
                if (ndef.maxSize < message.toByteArray().size) return "Tag is too small for this payment URI."
                ndef.writeNdefMessage(message)
                "NFC write OK — Solana Pay URI is now on the tag."
            } finally {
                try { ndef.close() } catch (_: Exception) { }
            }
        } catch (e: Exception) {
            "NFC write failed: ${e.message ?: "unknown error"}"
        }
    }

    companion object {
        const val CHANNEL_ID = "geckotap_alerts"
        const val CHANNEL_NAME = "Pocket Alert Guard"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            try {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) != null) return
                val channel = NotificationChannel(
                    CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Live CoinGecko trending-pool alerts from GeckoTap Pocket Radar"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            } catch (_: Exception) {
            }
        }

        // NFC Forum URI identifier codes (subset used by NdefRecord.createUri).
        private val URI_PREFIXES = listOf(
            "", "http://www.", "https://www.", "http://", "https://", "tel:", "mailto:",
            "ftp://anonymous:anonymous@", "ftp://ftp.", "ftps://", "sftp://", "smb://",
            "nfs://", "ftp://", "dav://", "news:", "telnet://", "imap:", "rtsp://",
            "urn:", "pop:", "sip:", "sips:", "tftp:", "btspp://", "btl2cap://",
            "btgoep://", "tcpobex://", "irdaobex://", "file://", "urn:epc:id:",
            "urn:epc:tag:", "urn:epc:pat:", "urn:epc:raw:", "urn:epc:", "urn:nfc:",
        )
    }
}
