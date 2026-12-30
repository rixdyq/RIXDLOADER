package com.rixdloader.app

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.DocumentsContract
import android.view.*
import android.widget.*
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import java.net.URL
import kotlin.concurrent.thread

class Palette(val name: String, val bg: Int, val card: Int, val accent: Int, val text: Int)
private fun c(s: String) = Color.parseColor(s)
private val palettes = listOf(
    Palette("Midnight Cyan", c("#0B1117"), c("#141D26"), c("#22D3EE"), c("#EAF2F8")),
    Palette("Ocean Blue", c("#0A1322"), c("#132036"), c("#4C8DFF"), c("#EAF0FA")),
    Palette("Neon Purple", c("#100C1A"), c("#1C162B"), c("#B47CFF"), c("#F1ECFA")),
    Palette("Crimson Red", c("#140B0D"), c("#231317"), c("#FF5468"), c("#FAECEE")),
    Palette("Emerald Green", c("#08130F"), c("#11221B"), c("#34D399"), c("#E8F7F0")),
    Palette("Sunset Orange", c("#150E09"), c("#241912"), c("#FF9444"), c("#FAF0E8")),
    Palette("Rose Pink", c("#150C12"), c("#24151F"), c("#FF70AE"), c("#FAECF3")),
    Palette("Pure AMOLED", c("#000000"), c("#101010"), c("#22D3EE"), c("#F2F2F2")),
    Palette("Minimal White", c("#F6F7F9"), c("#FFFFFF"), c("#0E7490"), c("#111827")))

private const val IDLE = "Tidak ada unduhan aktif."

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("rix", MODE_PRIVATE) }
    private val p get() = palettes[prefs.getInt("theme", 0)]
    private var tab = 0
    private var link = ""
    private var message = ""
    private var details: Pair<String, String>? = null
    private var image: Bitmap? = null
    private var heights = listOf<Int>()
    private var scroll: ScrollView? = null
    private var shownTab = 0
    private var seen: String? = null
    private var thumbUrl = ""
    private var album = false
    private var photo = ""
    private var albumName = ""
    private var sizes = mapOf<String, String>()
    private val covers = android.util.LruCache<String, Bitmap>(24)
    private val loader = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var live: TextView? = null
    private var bar: ProgressBar? = null
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            live?.text = DownloadService.status
            bar?.progress = DownloadService.percent
            val now = prefs.getString("history", "[]")
            val done = bar != null && tab == 0 && finished()
            if (tab == 0 && (now != seen || (done && live?.tag != true))) render()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 0)
        shared(intent)
        thread { runCatching { YoutubeDL.getInstance().init(applicationContext); FFmpeg.getInstance().init(applicationContext) } }
    }
    override fun onResume() { super.onResume(); render(); handler.post(tick) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); shared(i) }
    private fun shared(i: Intent) { i.getStringExtra(Intent.EXTRA_TEXT)?.let { link = find(it); tab = 0 } }
    private fun find(s: String) = Regex("https://\\S+").find(s)?.value ?: ""

    private fun View.bounce() = setOnTouchListener { v, e ->
        val down = e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE
        val scale = if (down) 0.95f else 1f
        v.animate().scaleX(scale).scaleY(scale).setDuration(90).start()
        false
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, r: Int = 16) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun LinearLayout.label(s: String, size: Float = 14f, color: Int = p.text, bold: Boolean = false) =
        TextView(context).also {
            it.text = s; it.textSize = size; it.setTextColor(color)
            if (bold) it.typeface = Typeface.DEFAULT_BOLD
            it.setPadding(0, dp(3), 0, dp(3)); addView(it)
        }
    private fun LinearLayout.card(build: LinearLayout.() -> Unit) {
        val box = column().apply { background = shape(p.card, 24); setPadding(dp(16), dp(16), dp(16), dp(16)); build() }
        addView(box, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    }
    private fun LinearLayout.row(vararg items: Pair<String, () -> Unit>, filled: Boolean = false, cols: Int = 0) {
        val line = LinearLayout(context)
        items.forEachIndexed { i, (name, action) ->
            val b = TextView(context).apply {
                text = name; gravity = Gravity.CENTER; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
                val solid = filled && i == 0
                setTextColor(if (solid) p.bg else p.accent)
                background = shape(if (solid) p.accent else (p.accent and 0xFFFFFF) or 0x22000000, 12)
                setOnClickListener { action() }
                bounce()
            }
            line.addView(b, LinearLayout.LayoutParams(0, dp(if ('\n' in name) 56 else 44), 1f).apply { if (i > 0) leftMargin = dp(8) })
        }
        repeat(cols - items.size) { line.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f).apply { leftMargin = dp(8) }) }
        addView(line, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }

    private fun render() {
        val changed = shownTab != tab
        val y = if (shownTab == tab) scroll?.scrollY ?: 0 else 0
        shownTab = tab; seen = prefs.getString("history", "[]")
        live = null; bar = null
        window.statusBarColor = p.bg; window.navigationBarColor = p.card
        window.decorView.systemUiVisibility = if (p.name == "Minimal White")
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
        val page = column().apply { setPadding(dp(16), dp(20), dp(16), dp(20)) }
        when (tab) { 0 -> page.home(); 2 -> page.files(true); 3 -> page.files(false); else -> page.settings() }
        val nav = LinearLayout(this).apply { setBackgroundColor(p.card); setPadding(0, dp(8), 0, dp(8)) }
        listOf(Triple(0, R.drawable.ic_home, "Home"), Triple(2, R.drawable.ic_music, "Music"),
            Triple(3, R.drawable.ic_history, "History"), Triple(4, R.drawable.ic_settings, "Settings"))
            .forEach { (i, image, name) ->
                val item = column().apply {
                    gravity = Gravity.CENTER
                    val color = if (i == tab) p.accent else (p.text and 0xFFFFFF) or 0x88000000.toInt()
                    addView(icon(image, color).apply {
                        setPadding(dp(16), dp(4), dp(16), dp(4))
                        if (i == tab) background = shape((p.accent and 0xFFFFFF) or 0x22000000, 16)
                    }, LinearLayout.LayoutParams(dp(56), dp(30)))
                    label(name, 11f, color, i == tab).gravity = Gravity.CENTER
                    setOnClickListener { tab = i; render() }
                    bounce()
                }
                nav.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
            }
        if (changed) {
            page.alpha = 0f; page.translationY = dp(12).toFloat()
            page.animate().alpha(1f).translationY(0f).setDuration(180).start()
        }
        setContentView(column().apply {
            setBackgroundColor(p.bg)
            val view = ScrollView(context).apply { addView(page) }
            scroll = view; view.post { view.scrollTo(0, y) }
            addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
            if (tab == 0 && DownloadService.status != IDLE) progressCard()
            addView(nav)
        })
    }

    private val dim get() = (p.text and 0xFFFFFF) or 0x99000000.toInt()
    private val soft get() = (p.accent and 0xFFFFFF) or 0x22000000
    private fun icon(res: Int, color: Int) = ImageView(this).apply {
        setImageResource(res); imageTintList = android.content.res.ColorStateList.valueOf(color)
    }

    private fun LinearLayout.home() {
        val head = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(icon(R.drawable.ic_download, p.bg).apply {
            background = shape(p.accent, 14); setPadding(dp(10), dp(10), dp(10), dp(10))
        }, LinearLayout.LayoutParams(dp(46), dp(46)))
        head.addView(column().apply {
            setPadding(dp(12), 0, 0, 0)
            label("RIXDLOADER", 21f, bold = true)
            label("All-in-One Media Downloader", 12f, dim)
        })
        addView(head)
        card {
            label("Unduh dari link", 18f, bold = true)
            label("Tempel link video atau musik di bawah ini", 13f, dim)
            val box = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; background = shape(p.bg, 16) }
            val input = EditText(context).apply {
                setText(link); hint = "https://"; setSingleLine(); textSize = 14f
                setTextColor(p.text); setHintTextColor(dim); background = null
                setPadding(dp(14), dp(14), dp(8), dp(14))
            }
            box.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
            box.addView(TextView(context).apply {
                text = "Tempel"; textSize = 13f; setTextColor(p.accent); typeface = Typeface.DEFAULT_BOLD
                background = shape(soft, 12); setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener {
                    val clip = getSystemService(ClipboardManager::class.java).primaryClip
                    link = find(clip?.getItemAt(0)?.coerceToText(context).toString()); render()
                }
                bounce()
            }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
            addView(box, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            row("Cek media" to { link = input.text.toString().trim(); inspect() }, filled = true)
        }
        if (message.isNotEmpty()) card { label(message, 13f) }
        if (details == null) image?.let { art ->
            card { addView(ImageView(context).apply { setImageBitmap(art); scaleType = ImageView.ScaleType.CENTER_CROP
                background = shape(p.bg, 18); clipToOutline = true }, LinearLayout.LayoutParams(-1, dp(188))) }
        }
        details?.let { (title, meta) ->
            card {
                image?.let { addView(ImageView(context).apply {
                    setImageBitmap(it); scaleType = ImageView.ScaleType.CENTER_CROP
                    background = shape(p.bg, 18); clipToOutline = true
                }, LinearLayout.LayoutParams(-1, dp(188)).apply { bottomMargin = dp(8) }) }
                label(title, 16f, bold = true).maxLines = 2
                label(meta, 12f, dim)
                qualities()
            }
        }
        val all = history()
        val stats = LinearLayout(context)
        listOf("${all.size}" to "File diunduh", "${all.sumOf { it.optLong("size") } / 1048576} MB" to "Total ukuran")
            .forEachIndexed { i, (value, name) ->
                val tile = column().apply {
                    background = shape(p.card, 20); setPadding(dp(16), dp(12), dp(16), dp(12))
                    label(value, 22f, p.accent, true); label(name, 12f, dim)
                }
                stats.addView(tile, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) leftMargin = dp(12) })
            }
        addView(stats, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        all.firstOrNull()?.let { last ->
            card {
                label("Terakhir diunduh", 12f, dim)
                label(last.optString("name"), 14f, bold = true).maxLines = 1
                setOnClickListener { tab = 3; render() }
                bounce()
            }
        }
        card {
            label("Platform", 15f, bold = true).gravity = Gravity.CENTER
            listOf("YouTube", "Instagram", "Facebook", "X", "TikTok", "Reddit", "Vimeo", "SoundCloud", "Pinterest", "Dailymotion")
                .chunked(5).forEach { names ->
                    val line = LinearLayout(context)
                    names.forEach { name -> line.addView(platform(name), LinearLayout.LayoutParams(0, -2, 1f)) }
                    addView(line, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
                }
        }
    }

    private fun platform(name: String) = column().apply {
        gravity = Gravity.CENTER
        setOnClickListener {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.${name.lowercase()}.com"))) }
                .onFailure { Toast.makeText(context, "Tidak bisa membuka $name", Toast.LENGTH_SHORT).show() }
        }
        bounce()
        val logo = resources.getIdentifier("logo_" + name.lowercase(), "drawable", packageName)
        val icon = if (logo != 0) ImageView(context).apply { setImageResource(logo) }
            else TextView(context).apply {
                text = name.take(1); gravity = Gravity.CENTER; textSize = 16f; setTextColor(p.accent)
                background = shape((p.accent and 0xFFFFFF) or 0x22000000, 20)
            }
        addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)))
        label(name, 10f, dim).gravity = Gravity.CENTER
    }

    private fun finished() = listOf("Selesai", "Gagal", "Dibatalkan").any { DownloadService.status.startsWith(it) }

    private fun LinearLayout.progressCard() = card {
        val done = finished()
        live = label(DownloadService.status).also { it.gravity = Gravity.CENTER; it.tag = done }
        bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            progress = DownloadService.percent
            progressTintList = android.content.res.ColorStateList.valueOf(p.accent)
        }
        addView(bar, LinearLayout.LayoutParams(-1, -2))
        if (done) row("Tutup" to { DownloadService.status = IDLE; render() })
        else row("Batalkan" to { startService(Intent(context, DownloadService::class.java).setAction("cancel")); Unit })
    }

    private fun history() = JSONArray(prefs.getString("history", "[]")).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    private fun LinearLayout.files(music: Boolean) {
        label(if (music) "Music" else "History", 24f, bold = true)
        val list = history().filter { !music || it.optString("type") == "a" }
        if (list.isEmpty()) card { label("Belum ada unduhan.") }
        list.forEach { item ->
            val uri = Uri.parse(item.getString("uri"))
            fun send(action: String) = runCatching {
                val mime = item.getString("mime")
                val i = Intent(action).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (action == Intent.ACTION_VIEW) i.setDataAndType(uri, mime) else i.setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                startActivity(Intent.createChooser(i, null))
            }.onFailure { Toast.makeText(context, "File tidak bisa dibuka", Toast.LENGTH_SHORT).show() }
            card {
                cover(item)
                label(item.getString("name"), 14f, bold = true).maxLines = 2
                label("${item.optLong("size") / 1048576} MB", 12f)
                row("Buka" to { send(Intent.ACTION_VIEW); Unit }, "Bagikan" to { send(Intent.ACTION_SEND); Unit }, "Hapus" to {
                    AlertDialog.Builder(context).setMessage("Hapus file ini?").setNegativeButton("Batal", null)
                        .setPositiveButton("Hapus") { _, _ ->
                            runCatching { DocumentsContract.deleteDocument(contentResolver, uri) }
                            val rest = history().filter { it.getString("uri") != uri.toString() }
                            prefs.edit().putString("history", JSONArray(rest).toString()).apply()
                            val art = item.optString("thumb")
                            if (art.isNotEmpty() && rest.none { it.optString("thumb") == art }) java.io.File(art).delete()
                            render()
                        }.show(); Unit
                })
            }
        }
        if (!music && list.isNotEmpty()) row("Bersihkan riwayat (file tetap ada)" to { prefs.edit().remove("history").apply(); render() })
    }

    private fun LinearLayout.cover(item: org.json.JSONObject) {
        val key = item.getString("uri")
        val view = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP; background = shape(p.bg, 16); clipToOutline = true
        }
        addView(view, LinearLayout.LayoutParams(-1, dp(170)).apply { bottomMargin = dp(8) })
        covers.get(key)?.let { view.setImageBitmap(it); return }
        loader.execute {
            val saved = BitmapFactory.decodeFile(item.optString("thumb"))
            val art = saved ?: runCatching {
                val media = android.media.MediaMetadataRetriever()
                try {
                    media.setDataSource(applicationContext, Uri.parse(key))
                    media.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: media.getFrameAtTime(3_000_000)
                } finally { media.release() }
            }.getOrNull()
            art?.let {
                val small = android.media.ThumbnailUtils.extractThumbnail(it, 640, 360)
                covers.put(key, small)
                runOnUiThread { view.setImageBitmap(small) }
            }
        }
    }

    private fun LinearLayout.settings() {
        label("Settings", 24f, bold = true)
        card {
            label("Penyimpanan", 15f, bold = true)
            for ((code, name) in listOf(1 to "video", 2 to "musik")) {
                label("Folder $name: " + (prefs.getString("dir$code", null)?.let { Uri.decode(it).substringAfterLast(':') } ?: "belum dipilih"), 13f)
                row("Pilih folder $name" to { pick(code) })
            }
        }
        card {
            label("Tema", 15f, bold = true)
            palettes.forEachIndexed { i, t ->
                val item = label((if (t == p) "●  " else "○  ") + t.name, 15f, t.accent, t == p)
                item.background = shape(t.bg, 10); item.setPadding(dp(14), dp(10), dp(14), dp(10))
                (item.layoutParams as LinearLayout.LayoutParams).apply { width = -1; topMargin = dp(6) }
                item.bounce()
                item.setOnClickListener { prefs.edit().putInt("theme", i).apply(); render() }
            }
        }
        card {
            label("Extractor", 15f, bold = true)
            row("Perbarui yt-dlp" to {
                work("Memperbarui…") {
                    val r = YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.STABLE)
                    runOnUiThread { message = "Pembaruan: $r"; render() }
                }
                tab = 0; render()
            })
        }
    }

    private fun LinearLayout.qualities() {
        fun option(name: String, mode: String) = (name + (sizes[mode]?.let { "\n$it" } ?: "")) to {
            val code = if (mode.startsWith("a")) 2 else 1
            if (prefs.getString("dir$code", null) == null) {
                Toast.makeText(context, "Pilih folder dulu, lalu pilih kualitas lagi", Toast.LENGTH_LONG).show(); pick(code)
            } else {
                if (DownloadService.status == IDLE || finished()) {
                    DownloadService.status = "Menyiapkan unduhan…"; DownloadService.percent = 0
                }
                startForegroundService(Intent(context, DownloadService::class.java).putExtra("url", if (mode.startsWith("i")) photo else link).putExtra("mode", mode).putExtra("thumb", thumbUrl).putExtra("album", if (album) albumName else null))
                render()
            }
        }
        if (photo.isNotEmpty()) { row(option("Unduh foto", "i:photo"), filled = true); return }
        if (!album) {
        label("Video", 16f, bold = true)
        val video = listOf(option("Terbaik", "v:best")) + heights.map { h ->
            val nice = listOf(144, 240, 360, 480, 720, 1080, 1440, 2160).find { kotlin.math.abs(it - h) <= 8 } ?: h
            option("${nice}p", "v:$h")
        }.distinctBy { it.first.substringBefore('\n') }
        video.chunked(3).forEach { row(*it.toTypedArray(), cols = 3) }
        }
        label("Audio", 16f, bold = true)
        row(option("Asli", "a:best"), option("M4A", "a:m4a"), option("MP3", "a:mp3"), filled = true)
    }

    private fun work(start: String, block: () -> Unit) {
        message = start; render()
        thread {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                block()
            } catch (e: Exception) { runOnUiThread { message = "Gagal: ${e.message}"; render() } }
        }
    }

    private fun inspect() {
        details = null; image = null; photo = ""
        val target = link
        if (!target.startsWith("https://") || Uri.parse(target).host.isNullOrEmpty()) {
            message = "URL tidak valid (wajib https)"; render(); return
        }
        if (Uri.parse(target).host.orEmpty().endsWith("spotify.com")) {
            message = "Spotify tidak didukung: lagunya dilindungi DRM."; render(); return
        }
        album = ("list=" in target && "v=" !in target) || "/browse/MPRE" in target || "/sets/" in target
        Regex("(?:youtu\\.be/|[?&]v=|/shorts/)([\\w-]{11})").find(target)?.let { found ->
            thread { loadArt("https://i.ytimg.com/vi/${found.groupValues[1]}/hqdefault.jpg", target) }
        }
        work("Membaca info media…") {
            if (album) {
                val out = YoutubeDL.getInstance().execute(YoutubeDLRequest(target).apply {
                    addOption("--flat-playlist"); addOption("-J")
                }).out
                val json = org.json.JSONObject(out)
                val entries = json.getJSONArray("entries")
                fun art(o: org.json.JSONObject?) = o?.optJSONArray("thumbnails")?.let { it.optJSONObject(it.length() - 1)?.optString("url") }
                val first = entries.optJSONObject(0)
                val covers = listOfNotNull(art(json), art(first),
                    first?.optString("id")?.takeIf { it.length == 11 }?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" })
                var cover = ""
                var picture: Bitmap? = null
                for (address in covers) {
                    picture = runCatching { URL(address).openStream().use(BitmapFactory::decodeStream) }.getOrNull()
                    if (picture != null) { cover = address; break }
                }
                val seconds = (0 until entries.length()).sumOf { entries.optJSONObject(it)?.optLong("duration") ?: 0L }
                runOnUiThread {
                    if (target != link) return@runOnUiThread
                    albumName = json.optString("title", "Album").removePrefix("Album - ")
                    details = albumName to "Album/EP • ${entries.length()} lagu"
                    heights = emptyList(); thumbUrl = cover; image = picture ?: image
                    sizes = if (seconds <= 0) emptyMap() else mapOf("a:best" to 135, "a:m4a" to 128, "a:mp3" to 245)
                        .mapValues { "±" + String.format("%.0f MB", it.value * seconds * 125 / 1048576.0) }; message = ""; render()
                }
                return@work
            }
            val m = try { YoutubeDL.getInstance().getInfo(YoutubeDLRequest(target).apply { addOption("--no-playlist"); addOption("--extractor-args", "youtube:skip=hls,dash,translated_subs"); addOption("--js-runtimes", "quickjs:${applicationInfo.nativeLibraryDir}/libqjs.so") }) } catch (e: Exception) {
                val found = findPhoto(target) ?: throw e
                runOnUiThread {
                    if (target != link) return@runOnUiThread
                    photo = found; thumbUrl = found; heights = emptyList(); sizes = emptyMap()
                    details = "Foto" to (Uri.parse(target).host ?: "-"); message = ""; render()
                }
                loadArt(found, target)
                return@work
            }
            runOnUiThread {
                if (target != link) return@runOnUiThread
                val date = m.uploadDate?.let { if (it.length == 8) "${it.substring(6)}/${it.substring(4, 6)}/${it.take(4)}" else it } ?: "-"
                heights = m.formats.orEmpty().map { it.height }.filter { it > 0 }.distinct().sortedDescending()
                val all = m.formats.orEmpty()
                fun bytes(x: com.yausername.youtubedl_android.mapper.VideoFormat) = x.fileSize.toLong().takeIf { it > 0 }
                    ?: x.fileSizeApproximate.toLong().takeIf { it > 0 } ?: (x.tbr.toLong() * m.duration.toLong() * 125)
                val sounds = all.filter { it.vcodec == "none" && it.acodec != "none" }
                val best = sounds.maxByOrNull { it.abr.toLong() }
                val aac = sounds.filter { it.acodec?.startsWith("mp4a") == true }.maxByOrNull { it.abr.toLong() } ?: best
                fun show(n: Long) = if (n <= 0) null else "±" + String.format("%.1f MB", n / 1048576.0)
                fun video(h: Int): String? {
                    val list = all.filter { it.height == h && it.vcodec != "none" }
                    val pick = list.filter { it.vcodec?.startsWith("avc") == true }.maxByOrNull { it.tbr.toLong() }
                        ?: list.maxByOrNull { it.tbr.toLong() } ?: return null
                    val size = bytes(pick)
                    if (size <= 0) return null
                    return show(size + if (pick.acodec == "none") aac?.let { bytes(it) } ?: 0L else 0L)
                }
                val found = mutableMapOf<String, String>()
                heights.forEach { h -> video(h)?.let { found["v:$h"] = it } }
                heights.firstOrNull()?.let { h -> found["v:$h"]?.let { found["v:best"] = it } }
                best?.let { x -> show(bytes(x))?.let { found["a:best"] = it } }
                aac?.let { x -> show(bytes(x))?.let { found["a:m4a"] = it } }
                show(245L * m.duration.toLong() * 125)?.let { found["a:mp3"] = it }
                sizes = found
                details = (m.title ?: "Tanpa judul") to "${m.uploader ?: "-"} • ${m.duration / 60}:${"%02d".format(m.duration % 60)} • $date"
                thumbUrl = m.thumbnail ?: ""; message = ""; render()
            }
            m.thumbnail?.let { loadArt(it, target) }
        }
    }

    private fun findPhoto(address: String): String? = runCatching {
        val connection = URL(address).openConnection() as java.net.HttpURLConnection
        connection.connectTimeout = 15000; connection.readTimeout = 15000
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10) Mobile")
        try {
            if (connection.contentType?.startsWith("image/") == true) address
            else {
                val html = connection.inputStream.bufferedReader().use { it.readText() }
                Regex("<meta[^>]+og:image[\"'][^>]*>").find(html)?.value
                    ?.let { Regex("content=[\"']([^\"']+)").find(it)?.groupValues?.get(1) }
                    ?.replace("&amp;", "&")?.takeIf { it.startsWith("https://") }
            }
        } finally { connection.disconnect() }
    }.getOrNull()

    private fun loadArt(address: String, target: String) {
        val art = runCatching { URL(address).openStream().use(BitmapFactory::decodeStream) }.getOrNull() ?: return
        runOnUiThread { if (target == link) { image = art; render() } }
    }

    private fun pick(code: Int) = startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), code)

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        contentResolver.takePersistableUriPermission(uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        prefs.edit().putString("dir$code", uri.toString()).apply()
    }
}
