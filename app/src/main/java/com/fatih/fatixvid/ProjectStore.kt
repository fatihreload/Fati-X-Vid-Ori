package com.fatih.fatixvid

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Data satu sesi editor: proyek baru (project = null) atau proyek tersimpan yang dibuka kembali. */
class EditorSession(
    val id: String,
    val name: String,
    val createdAt: Long,
    val settings: ProjectSettings,
    val project: Project? = null,
    val notice: String? = null,
)

/**
 * Penyimpanan proyek: satu berkas JSON per proyek di filesDir/projects.
 * Irama otomatis (berkas WAV di cache) disalin ke folder media proyek supaya tidak hilang.
 */
object ProjectStore {
    class Meta(
        val id: String,
        val name: String,
        val createdAt: Long,
        val updatedAt: Long,
        val ratio: Ratio,
        val fps: Int,
        val resolution: Int,
        val bgColor: Int,
        val durationMs: Long,
        val clipCount: Int,
    )

    class Loaded(val meta: Meta, val project: Project, val missing: Int)

    fun defaultName(): String =
        "Proyek " + SimpleDateFormat("d MMM HH:mm", Locale("id", "ID")).format(Date())

    fun formatDate(ms: Long): String =
        SimpleDateFormat("d MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(ms))

    private fun root(ctx: Context): File = File(ctx.filesDir, "projects").apply { mkdirs() }
    private fun fileOf(ctx: Context, id: String) = File(root(ctx), "$id.json")
    private fun mediaDir(ctx: Context, id: String) = File(root(ctx), "$id.media")

    /** Meminta akses baca yang tetap untuk [uri] agar bisa dibuka lagi nanti. Tidak semua sumber mengizinkannya. */
    fun keepAccess(ctx: Context, uri: Uri) {
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) {
            // sumber tidak mendukung izin permanen
        }
    }

    // ------------------------------------------------------------------ simpan

    fun save(ctx: Context, id: String, name: String, createdAt: Long, p: Project) {
        val media = mediaDir(ctx, id)
        val cacheRhythm = File(ctx.cacheDir, "rhythm").canonicalPath
        // Salin irama otomatis dan jeda hening dari cache ke folder media proyek
        val audios = p.audios.map { a ->
            val path = a.uri.path
            if (a.uri.scheme == "file" && path != null && File(path).parentFile?.canonicalPath == cacheRhythm) {
                val src = File(path)
                if (!src.exists()) {
                    a
                } else {
                    media.mkdirs()
                    val dst = File(media, src.name)
                    if (!dst.exists()) src.copyTo(dst)
                    a.copy(uri = Uri.fromFile(dst))
                }
            } else a
        }
        val saved = p.copy(audios = audios)

        val json = JSONObject()
            .put("version", 1)
            .put("id", id)
            .put("name", name)
            .put("createdAt", createdAt)
            .put("updatedAt", System.currentTimeMillis())
            .put("ratio", saved.ratio.name)
            .put("fps", saved.fps)
            .put("resolution", saved.resolution)
            .put("bgColor", saved.bgColor)
            .put("durationMs", saved.totalMs)
            .put("clipCount", saved.clips.size)
            .put("clips", JSONArray().also { a -> saved.clips.forEach { a.put(clipToJson(it)) } })
            .put("overlays", JSONArray().also { a -> saved.overlays.forEach { a.put(overlayToJson(it)) } })
            .put("audios", JSONArray().also { a -> saved.audios.forEach { a.put(audioToJson(it)) } })

        val tmp = File(root(ctx), "$id.json.tmp")
        tmp.writeText(json.toString())
        if (!tmp.renameTo(fileOf(ctx, id))) {
            fileOf(ctx, id).writeText(json.toString())
            tmp.delete()
        }

        // Bersihkan irama lama yang tidak dipakai lagi
        val used = saved.audios
            .mapNotNull { it.uri.path?.let { p2 -> File(p2) } }
            .filter { it.parentFile?.canonicalPath == media.canonicalPath }
            .map { it.name }
            .toSet()
        media.listFiles()?.forEach { if (it.name !in used) it.delete() }
    }

    // ------------------------------------------------------------------ daftar & buka

    fun list(ctx: Context): List<Meta> =
        (root(ctx).listFiles { f -> f.name.endsWith(".json") } ?: emptyArray())
            .mapNotNull { f -> runCatching { parseMeta(JSONObject(f.readText())) }.getOrNull() }
            .sortedByDescending { it.updatedAt }

    fun load(ctx: Context, id: String): Loaded? = runCatching {
        val o = JSONObject(fileOf(ctx, id).readText())
        val meta = parseMeta(o)
        var missing = 0

        val clips = o.optJSONArray("clips").toList { clipFromJson(it) }.filter {
            readable(ctx, it.uri).also { ok -> if (!ok) missing++ }
        }
        val audios = o.optJSONArray("audios").toList { audioFromJson(it) }.filter {
            readable(ctx, it.uri).also { ok -> if (!ok) missing++ }
        }
        val overlays = o.optJSONArray("overlays").toList { overlayFromJson(it) }.filter {
            val needsFile = (it.kind == OverlayKind.IMAGE || it.kind == OverlayKind.VIDEO) && it.imageUri != null
            if (!needsFile) true else readable(ctx, it.imageUri!!).also { ok -> if (!ok) missing++ }
        }
        val project = Project(
            clips = clips, overlays = overlays, audios = audios,
            ratio = meta.ratio, fps = meta.fps, resolution = meta.resolution, bgColor = meta.bgColor,
        )
        Loaded(meta, project, missing)
    }.getOrNull()

    fun delete(ctx: Context, id: String) {
        fileOf(ctx, id).delete()
        mediaDir(ctx, id).deleteRecursively()
    }

    fun rename(ctx: Context, id: String, newName: String) {
        val f = fileOf(ctx, id)
        val o = JSONObject(f.readText()).put("name", newName)
        f.writeText(o.toString())
    }

    private fun readable(ctx: Context, uri: Uri): Boolean {
        if (uri.scheme == "file") return uri.path?.let { File(it).exists() } ?: false
        return try {
            ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (e: Exception) {
            false
        }
    }

    // ------------------------------------------------------------------ JSON

    private fun parseMeta(o: JSONObject) = Meta(
        id = o.getString("id"),
        name = o.optString("name", "Tanpa nama"),
        createdAt = o.optLong("createdAt"),
        updatedAt = o.optLong("updatedAt"),
        ratio = enumOr(o.optString("ratio"), Ratio.ORIGINAL),
        fps = o.optInt("fps", 30),
        resolution = o.optInt("resolution", 1080),
        bgColor = o.optInt("bgColor", DEFAULT_BG_COLOR),
        durationMs = o.optLong("durationMs"),
        clipCount = o.optInt("clipCount"),
    )

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        try {
            if (name.isNullOrEmpty()) default else enumValueOf<T>(name)
        } catch (e: IllegalArgumentException) {
            default
        }

    private fun <T> JSONArray?.toList(f: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        val out = ArrayList<T>(length())
        for (i in 0 until length()) out.add(f(getJSONObject(i)))
        return out
    }

    private fun JSONObject.putF(k: String, v: Float): JSONObject = put(k, v.toDouble())
    private fun JSONObject.f(k: String, d: Float): Float = optDouble(k, d.toDouble()).toFloat()

    private fun kfToJson(l: List<Keyframe>) = JSONArray().also { a ->
        l.forEach {
            a.put(JSONObject().put("t", it.t).putF("x", it.x).putF("y", it.y).putF("s", it.s).putF("r", it.r))
        }
    }

    private fun kfFromJson(a: JSONArray?): List<Keyframe> =
        a.toList { Keyframe(it.getLong("t"), it.f("x", 0f), it.f("y", 0f), it.f("s", 1f), it.f("r", 0f)) }

    private fun chromaToJson(c: ChromaKey) = JSONObject()
        .put("enabled", c.enabled).put("color", c.color)
        .putF("similarity", c.similarity).putF("smoothness", c.smoothness).putF("spill", c.spill)

    private fun chromaFromJson(o: JSONObject?): ChromaKey {
        if (o == null) return ChromaKey()
        val d = ChromaKey()
        return ChromaKey(
            enabled = o.optBoolean("enabled", false),
            color = o.optInt("color", d.color),
            similarity = o.f("similarity", d.similarity),
            smoothness = o.f("smoothness", d.smoothness),
            spill = o.f("spill", d.spill),
        )
    }

    private fun clipToJson(c: Clip) = JSONObject()
        .put("id", c.id).put("uri", c.uri.toString())
        .put("sourceMs", c.sourceMs).put("width", c.width).put("height", c.height)
        .put("trimStartMs", c.trimStartMs).put("trimEndMs", c.trimEndMs)
        .putF("speed", c.speed).put("rotation", c.rotation).put("flipH", c.flipH).putF("volume", c.volume)
        .put("filter", c.filter.name).putF("filterStrength", c.filterStrength)
        .putF("brightness", c.brightness).putF("contrast", c.contrast).putF("saturation", c.saturation)
        .putF("brilliance", c.brilliance).putF("sharpen", c.sharpen).putF("clarity", c.clarity)
        .putF("highlights", c.highlights).putF("shadows", c.shadows).putF("whites", c.whites)
        .putF("blacks", c.blacks).putF("temperature", c.temperature).putF("tint", c.tint)
        .putF("fade", c.fade).putF("vignette", c.vignette)
        .put("fx", c.fx.name)
        .putF("tx", c.tx).putF("ty", c.ty).putF("zoom", c.zoom).putF("tilt", c.tilt)
        .put("keyframes", kfToJson(c.keyframes))
        .put("chroma", chromaToJson(c.chroma))
        .put("speedCurve", JSONArray().also { a ->
            c.speedCurve.forEach { a.put(JSONObject().put("srcMs", it.srcMs).putF("speed", it.speed)) }
        })

    private fun clipFromJson(o: JSONObject): Clip {
        val sourceMs = o.getLong("sourceMs")
        return Clip(
            id = o.getLong("id"),
            uri = Uri.parse(o.getString("uri")),
            sourceMs = sourceMs,
            width = o.getInt("width"),
            height = o.getInt("height"),
            trimStartMs = o.optLong("trimStartMs", 0L),
            trimEndMs = o.optLong("trimEndMs", sourceMs),
            speed = o.f("speed", 1f),
            rotation = o.optInt("rotation", 0),
            flipH = o.optBoolean("flipH", false),
            volume = o.f("volume", 1f),
            filter = enumOr(o.optString("filter"), VidFilter.NORMAL),
            filterStrength = o.f("filterStrength", 1f),
            brightness = o.f("brightness", 0f),
            contrast = o.f("contrast", 0f),
            saturation = o.f("saturation", 0f),
            brilliance = o.f("brilliance", 0f),
            sharpen = o.f("sharpen", 0f),
            clarity = o.f("clarity", 0f),
            highlights = o.f("highlights", 0f),
            shadows = o.f("shadows", 0f),
            whites = o.f("whites", 0f),
            blacks = o.f("blacks", 0f),
            temperature = o.f("temperature", 0f),
            tint = o.f("tint", 0f),
            fade = o.f("fade", 0f),
            vignette = o.f("vignette", 0f),
            fx = enumOr(o.optString("fx"), ClipFx.NONE),
            tx = o.f("tx", 0f),
            ty = o.f("ty", 0f),
            zoom = o.f("zoom", 1f),
            tilt = o.f("tilt", 0f),
            keyframes = kfFromJson(o.optJSONArray("keyframes")),
            chroma = chromaFromJson(o.optJSONObject("chroma")),
            speedCurve = o.optJSONArray("speedCurve").toList { SpeedPoint(it.getLong("srcMs"), it.f("speed", 1f)) },
        )
    }

    private fun overlayToJson(o: Overlay): JSONObject {
        val j = JSONObject()
            .put("id", o.id).put("kind", o.kind.name).put("text", o.text)
            .put("startMs", o.startMs).put("durationMs", o.durationMs)
            .put("color", o.color).putF("size", o.size).putF("x", o.x).putF("y", o.y)
            .put("bold", o.bold).put("sourceMs", o.sourceMs).put("srcStartMs", o.srcStartMs)
            .putF("aspect", o.aspect).putF("rotation", o.rotation)
            .put("fx", o.fx.name).put("fxAll", o.fxAll)
            .put("keyframes", kfToJson(o.keyframes))
            .put("layer", o.layer)
            .put("chroma", chromaToJson(o.chroma))
        o.imageUri?.let { j.put("imageUri", it.toString()) }
        return j
    }

    private fun overlayFromJson(o: JSONObject) = Overlay(
        id = o.getLong("id"),
        kind = enumOr(o.optString("kind"), OverlayKind.TEXT),
        text = o.optString("text", ""),
        imageUri = o.optString("imageUri", "").takeIf { it.isNotEmpty() }?.let { Uri.parse(it) },
        startMs = o.optLong("startMs", 0L),
        durationMs = o.optLong("durationMs", 1000L),
        color = o.optInt("color", 0xFFFFFFFF.toInt()),
        size = o.f("size", 1f),
        x = o.f("x", 0f),
        y = o.f("y", 0f),
        bold = o.optBoolean("bold", true),
        sourceMs = o.optLong("sourceMs", 0L),
        srcStartMs = o.optLong("srcStartMs", 0L),
        aspect = o.f("aspect", 1f),
        rotation = o.f("rotation", 0f),
        fx = enumOr(o.optString("fx"), ClipFx.NONE),
        fxAll = o.optBoolean("fxAll", false),
        keyframes = kfFromJson(o.optJSONArray("keyframes")),
        layer = o.optInt("layer", 0),
        chroma = chromaFromJson(o.optJSONObject("chroma")),
    )

    private fun audioToJson(a: AudioClip) = JSONObject()
        .put("id", a.id).put("uri", a.uri.toString()).put("name", a.name)
        .put("sourceMs", a.sourceMs).put("trimStartMs", a.trimStartMs).put("trimEndMs", a.trimEndMs)
        .putF("volume", a.volume).put("generated", a.generated)

    private fun audioFromJson(o: JSONObject): AudioClip {
        val sourceMs = o.getLong("sourceMs")
        return AudioClip(
            id = o.getLong("id"),
            uri = Uri.parse(o.getString("uri")),
            name = o.optString("name", "Audio"),
            sourceMs = sourceMs,
            trimStartMs = o.optLong("trimStartMs", 0L),
            trimEndMs = o.optLong("trimEndMs", sourceMs),
            volume = o.f("volume", 1f),
            generated = o.optBoolean("generated", false),
        )
    }
}
