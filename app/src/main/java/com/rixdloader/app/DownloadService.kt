package com.rixdloader.app

import android.app.*
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors

class DownloadService : Service() {
    companion object {
        @Volatile var status = "Tidak ada unduhan aktif."
        @Volatile var percent = 0
    }
    private val queue = Executors.newSingleThreadExecutor()
    private val jobs = mutableSetOf<String>()
    @Volatile private var generation = 0
    private val manager by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        manager.createNotificationChannel(NotificationChannel("dl", "Unduhan", NotificationManager.IMPORTANCE_LOW))
    }

    private fun note(text: String, percent: Int = -1): Notification {
        val cancel = PendingIntent.getService(this, 0,
            Intent(this, javaClass).setAction("cancel"), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "dl").setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("RIXDLOADER").setContentText(text).setOnlyAlertOnce(true)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .addAction(Notification.Action.Builder(null, "Batal", cancel).build()).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "cancel") {
            generation++
            status = "Dibatalkan."; percent = 0
            YoutubeDL.getInstance().destroyProcessById("job")
            synchronized(jobs) { if (jobs.isEmpty()) stopSelf() }
            return START_NOT_STICKY
        }
        startForeground(1, note("Dalam antrean"))
        val url = intent?.getStringExtra("url") ?: return START_NOT_STICKY
        val mode = intent.getStringExtra("mode") ?: return START_NOT_STICKY
        val thumb = intent.getStringExtra("thumb") ?: ""
        val album = intent.getStringExtra("album")
        val key = "$mode $url"
        synchronized(jobs) { if (!jobs.add(key)) return START_NOT_STICKY }
        val mine = generation
        queue.execute {
            val temp = File(cacheDir, "job")
            try {
                if (mine == generation) {
                    download(url, mode, temp, thumb, album)
                    if (mine == generation) result(key, "Selesai")
                }
            } catch (e: Exception) {
                if (mine == generation) result(key, "Gagal: " + (e.message?.lines()?.filter { it.startsWith("ERROR") }?.joinToString("\n")?.ifEmpty { e.message }))
            } finally {
                temp.deleteRecursively()
                synchronized(jobs) {
                    jobs.remove(key)
                    if (jobs.isEmpty()) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun result(key: String, text: String) {
        status = text
        manager.notify(key.hashCode(), Notification.Builder(this, "dl")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("RIXDLOADER").setStyle(Notification.BigTextStyle().bigText(text)).build())
    }

    private fun download(url: String, mode: String, temp: File, thumb: String, album: String?) {
        YoutubeDL.getInstance().init(applicationContext)
        FFmpeg.getInstance().init(applicationContext)
        temp.deleteRecursively(); temp.mkdirs()
        val (type, quality) = mode.split(":")
        val request = YoutubeDLRequest(url).apply {
            if (album == null) addOption("--no-playlist") else {
                addOption("--yes-playlist"); addOption("--ignore-errors")
                addOption("--parse-metadata", "%(track_number,playlist_index)s:%(track_number)s")
                addOption("--parse-metadata", "%(album,playlist_title)s:%(album)s")
            }
            addOption("--js-runtimes", "quickjs:${applicationInfo.nativeLibraryDir}/libqjs.so")
            addOption("--embed-metadata")
            addOption("-o", "${temp.path}/" + (if (album == null) "" else "%(playlist_index)02d - ") + "%(title).150B [%(id)s].%(ext)s")
            if (type == "v") {
                val limit = if (quality == "best") "" else "[height<=$quality]"
                addOption("-f", "bv*$limit+ba/b$limit")
                addOption("-S", "res,vcodec:h264,acodec:aac")
                addOption("--merge-output-format", "mp4")
                addOption("--remux-video", "mp4")
            } else {
                addOption("-f", if (quality == "m4a") "ba[ext=m4a]/ba/b" else "ba/b")
                addOption("-x")
                if (quality != "best") {
                    addOption("--audio-format", quality)
                    addOption("--audio-quality", "0")
                    addOption("--embed-thumbnail")
                }
            }
        }
        val started = generation
        var track = ""
        try {
        if (type == "i") {
            val connection = java.net.URL(url).openConnection()
            connection.connectTimeout = 15000; connection.readTimeout = 30000
            val kind = connection.contentType.orEmpty()
            check(url.startsWith("https://") && kind.startsWith("image/")) { "Link bukan gambar" }
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(kind.substringBefore(';')) ?: "jpg"
            connection.getInputStream().use { input ->
                File(temp, "foto_${System.currentTimeMillis()}.$ext").outputStream().use { input.copyTo(it) }
            }
        } else YoutubeDL.getInstance().execute(request, "job") { p, eta, line ->
            Regex("Downloading item (\\d+) of (\\d+)").find(line)?.let { track = "Lagu ${it.groupValues[1]}/${it.groupValues[2]} • " }
            percent = p.toInt().coerceAtLeast(0)
            val speed = Regex("at\\s+(\\S+/s)").find(line)?.groupValues?.get(1) ?: "-"
            status = track + "Mengunduh $percent% • $speed • sisa ${if (eta < 0) "-" else "${eta}s"} • antrean ${synchronized(jobs) { jobs.size - 1 }}"
            manager.notify(1, note("${p.toInt().coerceAtLeast(0)}% • sisa ${eta}s", p.toInt()))
        } } catch (e: Exception) { if (album == null || started != generation) throw e }
        val dir = getSharedPreferences("rix", MODE_PRIVATE).getString("dir${if (type == "a") 2 else 1}", null)!!
        val tree = Uri.parse(dir)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val files = temp.listFiles().orEmpty().filter { it.isFile && (type == "i" || it.extension !in listOf("part", "ytdl", "jpg", "png", "webp")) }.sortedByDescending { it.name }
        check(files.isNotEmpty()) { "Tidak ada file dihasilkan" }
        var art = ""
        if (thumb.startsWith("https://")) runCatching {
            val out = File(filesDir, "thumbs/${thumb.hashCode()}.img").apply { parentFile?.mkdirs() }
            java.net.URL(thumb).openStream().use { input -> out.outputStream().use { input.copyTo(it) } }
            art = out.path
        }
        val folder = if (album == null) parent else DocumentsContract.createDocument(contentResolver, parent,
            DocumentsContract.Document.MIME_TYPE_DIR, album.replace('/', '-'))!!
        files.forEach { file ->
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension) ?: "application/octet-stream"
            val target = DocumentsContract.createDocument(contentResolver, folder, mime, file.name)!!
            contentResolver.openOutputStream(target)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            val prefs = getSharedPreferences("rix", MODE_PRIVATE)
            val old = org.json.JSONArray(prefs.getString("history", "[]"))
            val list = org.json.JSONArray().put(org.json.JSONObject().put("name", file.name).put("uri", target.toString())
                .put("mime", mime).put("type", type).put("thumb", art).put("size", file.length()))
            for (i in 0 until minOf(old.length(), 199)) list.put(old.get(i))
            prefs.edit().putString("history", list.toString()).apply()
        }
    }
}
