package com.example.data.support

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.core.config.RitaConfig

object SupportHelper {
    fun copyNumber(context: Context, number: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("RITA Support", number))
    }

    fun openDialer(context: Context, number: String) {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** Opens official WhatsApp chat link without inventing an account or requiring broad permissions. */
    fun openWhatsApp(context: Context): Boolean {
        return try {
            val uri = Uri.parse("https://wa.me/${RitaConfig.SUPPORT_WHATSAPP_E164}")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Launches Imo if installed on the device without inventing a username or URL. */
    fun openImoIfInstalled(context: Context): Boolean {
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage("com.imo.android.imoim")
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}
