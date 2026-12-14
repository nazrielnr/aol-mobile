package com.aol.moneytracker.presentation.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.aol.moneytracker.R
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

/** A built-in card picture. The bank's logo, chip and contactless mark are part of the picture. */
data class CardArt(
    val key: String,
    val label: String,
    /** The institution that wears this picture by default, if any. */
    val providerKey: String?,
    @DrawableRes val res: Int
)

/** A picture ready to be drawn as a card, with inks that read over it. */
class CardFace(
    val image: ImageBitmap,
    /** The built-in picture this is; null for one the user brought. */
    val art: CardArt?,
    val topInk: Color,
    val bottomStartInk: Color,
    val bottomEndInk: Color
)

/**
 * What a wallet stores as its card design: null follows the institution, [PLAIN] is the flat colour
 * card, `art:<key>` is a built-in picture and `file:<name>` one the user picked.
 */
object CardDesigns {
    const val PLAIN = "plain"
    private const val ART = "art:"
    private const val FILE = "file:"
    private const val FOLDER = "card_designs"
    private const val IMPORT_WIDTH = 1080

    val all: List<CardArt> = listOf(
        CardArt("bca", "BCA", "bca", R.drawable.card_bca),
        CardArt("bri", "BRI", "bri", R.drawable.card_bri),
        CardArt("bni", "BNI", "bni", R.drawable.card_bni),
        CardArt("mandiri", "Mandiri", "mandiri", R.drawable.card_mandiri),
        CardArt("bsi", "BSI", "bsi", R.drawable.card_bsi),
        CardArt("bsi_masjid", "BSI Masjid", null, R.drawable.card_bsi_masjid),
        CardArt("jago", "Jago", "jago", R.drawable.card_jago),
        CardArt("blu", "blu", "blu-bca", R.drawable.card_blu),
        CardArt("jenius", "Jenius", "jenius", R.drawable.card_jenius),
        CardArt("seabank", "SeaBank", "seabank", R.drawable.card_seabank),
        CardArt("bnc", "BNC", "bnc", R.drawable.card_bnc),
        CardArt("ocbc", "OCBC", "ocbc-nisp", R.drawable.card_ocbc),
        CardArt("cimb", "CIMB Niaga", "cimb-niaga", R.drawable.card_cimb),
        CardArt("permata", "PermataBank", "permata", R.drawable.card_permata),
        CardArt("danamon", "Danamon", "danamon", R.drawable.card_danamon),
        CardArt("btn", "BTN", "btn", R.drawable.card_btn),
        CardArt("maybank", "Maybank", "maybank", R.drawable.card_maybank),
        CardArt("allo", "Allo Bank", "allo", R.drawable.card_allo),
        CardArt("mega", "Bank Mega", "mega", R.drawable.card_mega),
        CardArt("muamalat", "Muamalat", "muamalat", R.drawable.card_muamalat),
        CardArt("gopay", "GoPay", "gopay", R.drawable.card_gopay),
        CardArt("ovo", "OVO", "ovo", R.drawable.card_ovo),
        CardArt("dana", "DANA", "dana", R.drawable.card_dana),
        CardArt("shopeepay", "ShopeePay", "shopee-pay", R.drawable.card_shopeepay),
        CardArt("linkaja", "LinkAja", "linkaja", R.drawable.card_linkaja),
        CardArt("astrapay", "AstraPay", "astra-pay", R.drawable.card_astrapay),
        CardArt("mandiri_emoney", "Mandiri e-money", "mandiri-e-money", R.drawable.card_mandiri_emoney),
        CardArt("flazz", "BCA Flazz", "bca-flazz", R.drawable.card_flazz),
        CardArt("brizzi", "BRI Brizzi", "bri-brizzi", R.drawable.card_brizzi),
        CardArt("tapcash", "BNI TapCash", "bni-tapcash", R.drawable.card_tapcash),
        CardArt("jakcard", "JakCard", "jakcard", R.drawable.card_jakcard),
        CardArt("tunai", "Dompet Tunai", "cash", R.drawable.card_tunai)
    )

    fun of(art: CardArt): String = ART + art.key

    // Room for every picture at once: a deck keeps a card per wallet on screen, and one that falls
    // out of here is decoded again while a card is opening.
    private val faces = LruCache<String, CardFace>(48)
    private const val ART_WIDTH = 960

    private fun folder(context: Context) = File(context.filesDir, FOLDER)

    fun defaultArt(providerKey: String): CardArt? {
        val id = FinLogoMapping.resolveInstitution(providerKey).id
        return all.firstOrNull { it.providerKey == id }
    }

    /** The picture for a wallet, or null for the flat colour card. */
    fun face(context: Context, design: String?, providerKey: String): CardFace? {
        if (design == PLAIN) return null
        if (design != null && design.startsWith(FILE)) {
            val name = design.removePrefix(FILE)
            return faces.get(name)
                ?: BitmapFactory.decodeFile(File(folder(context), name).path)
                    ?.let { prepare(it, null).also { face -> faces.put(name, face) } }
                // A lost file falls back to the institution's own card.
                ?: face(context, null, providerKey)
        }
        val art = design?.removePrefix(ART)?.let { key -> all.firstOrNull { it.key == key } }
            ?: defaultArt(providerKey)
            ?: return null
        return faces.get(art.key)
            ?: BitmapFactory.decodeResource(context.resources, art.res, fitted(context))
                ?.let { prepare(it, art).also { face -> faces.put(art.key, face) } }
    }

    /** Built-in pictures are 960 wide; a smaller screen gets them no wider than it can show. */
    private fun fitted(context: Context) = BitmapFactory.Options().apply {
        val width = context.resources.displayMetrics.widthPixels
        if (width < ART_WIDTH) {
            inScaled = true
            inDensity = ART_WIDTH
            inTargetDensity = width
        }
    }

    private fun prepare(bitmap: Bitmap, art: CardArt?): CardFace {
        val top = inkOver(bitmap, 0.60f, 0.08f, 0.95f, 0.30f)
        val bottomStart = inkOver(bitmap, 0.05f, 0.76f, 0.45f, 0.94f)
        val bottomEnd = inkOver(bitmap, 0.60f, 0.76f, 0.95f, 0.94f)
        // Kept in graphics memory only, which halves what a deck of pictures costs. The pixels
        // cannot be read after this, so the inks are picked first.
        val held = bitmap.copy(Bitmap.Config.HARDWARE, false)
        if (held != null) bitmap.recycle()
        return CardFace((held ?: bitmap).asImageBitmap(), art, top, bottomStart, bottomEnd)
    }

    /** White or navy, whichever stands out over that part of the picture (given in fractions). */
    private fun inkOver(bitmap: Bitmap, left: Float, top: Float, right: Float, bottom: Float): Color {
        var sum = 0f
        val steps = 8
        for (i in 0 until steps) {
            for (j in 0 until steps) {
                val x = (bitmap.width * (left + (right - left) * i / steps)).toInt()
                val y = (bitmap.height * (top + (bottom - top) * j / steps)).toInt()
                sum += Color(bitmap.getPixel(x, y)).luminance()
            }
        }
        return if (sum / (steps * steps) > 0.42f) Color(0xFF14213D) else Color.White
    }

    /**
     * Copies a picked image into the app, cropped from the middle to the shape of a card. Returns the
     * design to store, or null if the image cannot be read.
     */
    suspend fun import(context: Context, uri: Uri): String? {
        val request = ImageRequest.Builder(context)
            .data(uri)
            .size(IMPORT_WIDTH, (IMPORT_WIDTH / WalletPassRatio).roundToInt())
            .scale(Scale.FILL)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        return runCatching {
            val source = result.drawable.toBitmap()
            val width = minOf(source.width, (source.height * WalletPassRatio).roundToInt())
            val height = minOf(source.height, (source.width / WalletPassRatio).roundToInt())
            val cropped = Bitmap.createBitmap(
                source, (source.width - width) / 2, (source.height - height) / 2, width, height
            )
            val name = "${UUID.randomUUID()}.jpg"
            val target = File(folder(context).apply { mkdirs() }, name)
            target.outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            FILE + name
        }.getOrNull()
    }

    /** Deletes the imported images that no wallet uses any more. */
    fun prune(context: Context, inUse: List<String?>) {
        val keep = inUse.mapNotNull { it?.takeIf { d -> d.startsWith(FILE) }?.removePrefix(FILE) }.toSet()
        folder(context).listFiles()?.filterNot { it.name in keep }?.forEach { it.delete() }
    }
}
