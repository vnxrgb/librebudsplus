// LibreBuds - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.URL
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection

object HuaweiMedia {
    val models = mapOf(
        "freebuds-3" to "000027", "freebuds-4i" to "000124", "freebuds-5i" to "000145",
        "freebuds-6i" to "000153", "freebuds-pro" to "00003C", "freebuds-pro-2" to "000131",
        "freebuds-pro-3" to "000149", "freebuds-pro-4" to "000157", "freebuds-pro-5" to "00016D",
        "freebuds-se" to "00012B", "freebuds-se-2" to "000147", "freebuds-se-4-anc" to "000169",
        "freebuds-studio" to "00003B", "freeclip-2" to "000167", "freelace-pro" to "000117", "freelace-pro-2" to "00014D"
    )
    val images = mapOf(
        "iv_device_logo.png" to "product.png", "iv_device_logo_id_bar.png" to "bar.png",
        "iv_device_logo_id_pad.png" to "tablet.png", "mediacontroller_icon.png" to "media.png",
        "find_left_icon.png" to "find_left.png", "find_right_icon.png" to "find_right.png",
        "fit_left_icon.png" to "fit_left.png", "fit_right_icon.png" to "fit_right.png",
        "gesture_left.png" to "left.png", "gesture_right.png" to "right.png",
        "gesture_double_click.png" to "double.png", "gesture_triple_click.png" to "triple.png",
        "gesture_hold.png" to "hold.png", "gesture_swipe.png" to "swipe.png",
        "ota_device_icon.png" to "firmware.png", "ear_failed.png" to "failed.png",
        "detect_music.ogg" to "detect.ogg", "gesture_music_a.mp3" to "gesture_a.mp3", "gesture_music_b.mp3" to "gesture_b.mp3"
    )
    private val clips = setOf("connected.webp","connected_repeat.webp","detect.webp","detect_repeat.webp")
    private val gestureAnimations = setOf("double.webp", "triple.webp", "hold.webp", "swipe.webp")
    private val allowed = images.values.toSet() + clips + gestureAnimations + "case.png"
    private const val CDN = "https://smarthome-drcn.dbankcdn.cn/device/guide/AAM001/"
    private const val CONVERTED = "https://github.com/vnxrgb/librebudsplus/releases/download/huawei-media-v1/"
    private const val MAX_PACK = 32L*1024*1024
    private const val MAX_FILE = 8L*1024*1024
    private const val MAX_CACHE = 96L*1024*1024
    private val worker = Executors.newSingleThreadExecutor { Thread(it,"huawei-media").apply { isDaemon = true } }
    private val busy = mutableSetOf<String>()
    private val attempts = mutableMapOf<String,Long>()
    private val memory by lazy { object : LruCache<String,Bitmap>(8*1024*1024) {
        override fun sizeOf(key: String,value: Bitmap): Int = value.allocationByteCount
    } }
    private val version = MutableStateFlow(0L)
    val revisions = version.asStateFlow()
    private fun prefs(c: Context) = c.getSharedPreferences("settings",Context.MODE_PRIVATE)
    private fun root(c: Context) = File(c.cacheDir,"huawei-media-v1")
    fun enabled(c: Context) = prefs(c).getBoolean("official_media",true)
    fun setEnabled(c: Context,v: Boolean) { prefs(c).edit { putBoolean("official_media",v) }; changed(c) }
    private fun colorKey(profile: String,address: String) = "huawei_color_${profile}_${address.uppercase()}"
    private fun manualKey(profile: String,address: String) = colorKey(profile,address)+"_manual"
    fun manual(c: Context,profile: String,address: String): Boolean = prefs(c).contains(manualKey(profile,address))
    fun chooseColor(c: Context,profile: String,address: String,id: Int?) {
        prefs(c).edit { if(id==null) remove(manualKey(profile,address)) else putInt(manualKey(profile,address),id) }
        changed(c); request(c,profile,color(c,profile,address))
    }
    fun color(c: Context,profile: String?,address: String?): Int? =
        if (profile == null || address == null) null else prefs(c).getInt(manualKey(profile,address),prefs(c).getInt(colorKey(profile,address),-1)).takeIf { it in 0..255 }
    fun recordColor(c: Context,profile: String,address: String,id: Int) {
        if (profile !in models || id !in 0..255 || prefs(c).getInt(colorKey(profile,address),-1)==id) return
        prefs(c).edit { putInt(colorKey(profile,address),id) }; changed(c)
    }
    fun colorCode(profile: String?,id: Int?): String = if (id != null && id in 0..255 && (profile!="freebuds-6i" || id in setOf(1,2,7))) "%02X".format(java.util.Locale.ROOT,id)
        else if (profile=="freebuds-6i") "02" else "default"
    fun colors(c: Context,profile: String): List<Int> = if(profile=="freebuds-6i") listOf(1,2,7) else
        prefs(c).getString("huawei_colors_$profile","").orEmpty().split(",").mapNotNull { it.toIntOrNull(16) }
    private fun changed(c: Context) {
        synchronized(this) { version.value = version.value+1 }
        prefs(c).edit { putLong("official_media_revision",System.nanoTime()) }
    }
    private fun actual(c: Context,profile: String,code: String): String =
        if (code!="default") code else runCatching { File(root(c),"${models[profile]}-default").readText().trim() }
            .getOrNull()?.takeIf { it.matches(Regex("[0-9A-F]{2}")) } ?: "01"
    private fun bundled(profile: String,code: String,name: String): String? =
        if (profile=="freebuds-6i" && code in setOf("01","02","07") && (name=="product.png" || name=="case.png" || name in clips || name in gestureAnimations)) "huawei6i/$code/$name" else null
    private fun path(c: Context,profile: String,code: String,name: String): File? {
        val model = models[profile] ?: return null
        if (name !in allowed) return null
        return File(root(c),"${model}_${actual(c,profile,code)}/$name").takeIf { it.isFile && it.length() in 1L..MAX_FILE }
    }
    fun audio(c: Context,profile: String?,id: Int?,name: String): File? =
        if (profile==null || name !in setOf("detect.ogg","gesture_a.mp3","gesture_b.mp3")) null else path(c,profile,colorCode(profile,id),name)
    fun drawable(c: Context,profile: String,id: Int?,name: String): Drawable? {
        val code = colorCode(profile,id)
        return runCatching {
            val local = path(c,profile,code,name)
            val source = if (local!=null) ImageDecoder.createSource(local) else
                bundled(profile,code,name)?.let { ImageDecoder.createSource(c.assets,it) } ?: return null
            ImageDecoder.decodeDrawable(source)
        }.getOrNull()
    }
    private fun key(profile: String,code: String,name: String,size: Int) = "$profile/$code/$name/$size"
    fun bitmap(c: Context,profile: String?,id: Int?,name: String,size: Int=320): Bitmap? {
        if (profile==null || profile !in models || name !in allowed || !name.endsWith(".png")) return null
        val code=colorCode(profile,id); val k=key(profile,code,name,size)
        memory.get(k)?.let { return it }
        val f=path(c,profile,code,name); val asset=bundled(profile,code,name)
        if (f==null && asset==null) return null
        fun stream(): InputStream = if(f!=null) f.inputStream() else c.assets.open(asset!!)
        return runCatching {
            val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            stream().use { BitmapFactory.decodeStream(it,null,bounds) }
            if(bounds.outWidth !in 1..4096 || bounds.outHeight !in 1..4096) return null
            val o=BitmapFactory.Options().apply { inSampleSize=1 }
            while(maxOf(bounds.outWidth,bounds.outHeight)/o.inSampleSize > size*2) o.inSampleSize*=2
            val raw=stream().use { BitmapFactory.decodeStream(it,null,o) } ?: return null
            val ratio=minOf(1f,size.toFloat()/maxOf(raw.width,raw.height))
            val result=if(ratio<1) Bitmap.createScaledBitmap(raw,(raw.width*ratio).toInt().coerceAtLeast(1),(raw.height*ratio).toInt().coerceAtLeast(1),true) else raw
            memory.put(k,result); result
        }.getOrNull()
    }
    fun peek(profile: String?,id: Int?,name: String="product.png"): Bitmap? =
        profile?.let { memory.get(key(it,colorCode(it,id),name,128)) }
    fun request(context: Context,profile: String?,id: Int?) {
        if(profile==null || profile !in models) return
        val c=context.applicationContext; val code=colorCode(profile,id); val k="$profile/$code"
        synchronized(busy) {
            if(!busy.add(k)) return
            if(System.currentTimeMillis()-(attempts[k]?:0L) in 0L until 60_000L) { busy.remove(k); return }
            attempts[k]=System.currentTimeMillis()
        }
        worker.execute {
            try { if(enabled(c)) fetch(c,profile,code) }
            catch(e: Exception) { android.util.Log.d("HuaweiMedia","Pack unavailable for $k: ${e.javaClass.simpleName}") }
            finally {
                listOf("product.png","media.png","left.png","right.png","bar.png").forEach { bitmap(c,profile,id,it,128) }
                changed(c); synchronized(busy) { busy.remove(k) }
            }
        }
    }
    private fun fetch(c: Context,profile: String,requested: String) {
        val model=models.getValue(profile); val base=root(c).apply { mkdirs() }
        val current=File(base,"${model}_${actual(c,profile,requested)}")
        if(File(current,"complete").isFile) {
            current.setLastModified(System.currentTimeMillis())
            if(File(current,"animated").isFile || System.currentTimeMillis()-File(current,"complete").lastModified()<86_400_000L) return
        }
        val manifest=JSONObject(readUrl("$CDN$model/$model.json",1_000_000).toString(Charsets.UTF_8).trimStart('\uFEFF'))
        if(!manifest.optString("modelId").equals(model,true)) return
        val resources=manifest.optJSONObject("resourceMap") ?: return
        val colors=resources.keys().asSequence().filter { it.matches(Regex("[0-9A-Fa-f]{2}")) }.map { it.uppercase() }.toList()
        prefs(c).edit { putString("huawei_colors_$profile",colors.joinToString(",")) }
        val code=if(requested=="default") manifest.optString("defaultSubModelId").uppercase() else requested
        if(!code.matches(Regex("[0-9A-F]{2}"))) return
        val resourceKey=resources.keys().asSequence().firstOrNull { it.equals(code,true) } ?: return
        val pack=resources.optJSONObject(resourceKey)?.optString("resourceRemark") ?: return
        if(!pack.matches(Regex("[A-Za-z0-9_.-]+\\.zip"))) return
        val dest=File(base,"${model}_$code")
        val temp=File(base,".${model}_$code.tmp").apply { deleteRecursively(); mkdirs() }
        try {
            val converted=runCatching {
                extract(readUrl("$CONVERTED${model}_$code.zip",MAX_PACK),temp,true)
                File(temp,"product.png").isFile
            }.getOrDefault(false)
            if(!converted) { temp.deleteRecursively(); temp.mkdirs(); extract(readUrl("$CDN$model/$pack",MAX_PACK),temp,false) }
            if(!File(temp,"product.png").isFile) return
            File(temp,"complete").writeText("1")
            if(converted && File(temp,"connected.webp").isFile) File(temp,"animated").writeText("1")
            dest.deleteRecursively(); check(temp.renameTo(dest))
            if(requested=="default") File(base,"$model-default").writeText(code)
            memory.evictAll(); dest.setLastModified(System.currentTimeMillis())
            val dirs=base.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.lastModified() }
            var total=dirs.sumOf { d -> d.listFiles().orEmpty().sumOf { it.length() } }
            for(d in dirs) if(total>MAX_CACHE && d!=dest) { total-=d.listFiles().orEmpty().sumOf { it.length() }; d.deleteRecursively() }
        } finally { temp.deleteRecursively() }
    }
    private fun readUrl(url: String,limit: Long): ByteArray {
        val conn=URL(url).openConnection() as HttpsURLConnection
        conn.connectTimeout=12_000; conn.readTimeout=20_000
        try { require(conn.responseCode==200); require(conn.contentLengthLong<=limit); return conn.inputStream.use { limited(it,limit) } }
        finally { conn.disconnect() }
    }
    private fun limited(s: InputStream,limit: Long): ByteArray {
        val o=java.io.ByteArrayOutputStream(); val buf=ByteArray(16384); var n=0L
        while(true) { val count=s.read(buf); if(count<0) break; n+=count; require(n<=limit); o.write(buf,0,count) }
        return o.toByteArray()
    }
    private fun extract(data: ByteArray,dir: File,converted: Boolean) {
        var count=0; var total=0L
        ZipInputStream(data.inputStream()).use { zip ->
            while(true) {
                val e=zip.nextEntry ?: break; require(++count<=200)
                val base=e.name.substringAfterLast('/')
                val name=if(converted) base.takeIf { it in allowed } else images[base]
                if(!e.isDirectory && name!=null) {
                    val bytes=limited(zip,MAX_FILE); total+=bytes.size; require(total<=MAX_PACK)
                    File(dir,name).writeBytes(bytes)
                }
                zip.closeEntry()
            }
        }
    }
}
