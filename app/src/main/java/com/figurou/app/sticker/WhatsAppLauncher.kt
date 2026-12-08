package com.figurou.app.sticker

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.figurou.app.data.StickerPack

object WhatsAppLauncher {

    private val PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    /** Pacote do WhatsApp instalado (normal primeiro, depois Business) ou null. */
    fun installedPackage(context: Context): String? {
        val pm = context.packageManager
        for (p in PACKAGES) {
            try {
                pm.getPackageInfo(p, 0)
                return p
            } catch (e: PackageManager.NameNotFoundException) {
                // tenta o próximo
            }
        }
        return null
    }

    fun buildIntent(pack: StickerPack, whatsappPackage: String): Intent =
        Intent().apply {
            action = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
            setPackage(whatsappPackage)
            putExtra("sticker_pack_id", pack.id)
            putExtra("sticker_pack_authority", StickerContentProvider.AUTHORITY)
            putExtra("sticker_pack_name", pack.name)
        }
}
