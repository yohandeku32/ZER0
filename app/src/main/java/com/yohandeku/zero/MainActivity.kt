package com.yohandeku.zero

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.*

private val lime = Color(0xFFACF84C)
private val dark = Color(0xFF212427)
private val muted = Color(0xFFD1D1D4)

class MainActivity : ComponentActivity() {
    private val model by viewModels<CacheModel>()
    private var refresh = true
    override fun onResume() {
        super.onResume()
        if (refresh || model.phase == Phase.ACCESS) model.scan()
        refresh = false
    }
    private fun settings(pkg: String?) {
        val intent = if (pkg == null) Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        refresh = true
        runCatching { startActivity(intent) }.onFailure { model.message = "Buka Pengaturan Android secara manual." }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = lime, onPrimary = dark,
                background = dark, surface = dark, onSurface = Color.White)) {
                Surface(Modifier.fillMaxSize()) { Home(model, ::settings) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Home(m: CacheModel, settings: (String?) -> Unit) {
    var changing by remember { mutableStateOf(false) }
    if (m.mode == null || changing) {
        androidx.activity.compose.BackHandler(enabled = changing) { changing = false }
        Intro(m.mode) {
            m.choose(it)
            changing = false
        }
        return
    }
    var cacheOpen by remember { mutableStateOf(false) }
    val manualMode = m.mode == Mode.MANUAL
    var menu by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf(0) }
    var sorting by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val ready = m.phase == Phase.READY
    val list = rememberLazyListState()
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(m.message) {
        m.message?.let { snack.showSnackbar(it); m.message = null }
    }
    LaunchedEffect(sort, m.phase) {
        if (m.phase != Phase.CLEAN) list.scrollToItem(0)
    }
    val rows = remember(m.rows, sort) {
        when (sort) {
            1 -> m.rows.reversed()
            2 -> m.rows.sortedBy { it.label.lowercase() }
            else -> m.rows
        }
    }
    val bytes = if (manualMode) m.total else if (m.phase == Phase.CLEAN) m.remaining else m.chosen
    Column(Modifier.safeDrawingPadding().padding(horizontal = 20.dp)) {
        FileDashboard(m.phase == Phase.CLEAN || m.phase == Phase.SCAN,
            when (m.phase) {
                Phase.ACCESS -> "Beri akses"
                Phase.SCAN -> "…"
                else -> sizeText(m.total)
            }, cacheOpen, { if (m.phase == Phase.ACCESS) settings(null) else cacheOpen = it }) { filesBusy, fileBytes, reviewing, scanFiles, fileRows ->
        val scanning = filesBusy || m.phase == Phase.SCAN
        val idle = !scanning && m.phase != Phase.CLEAN
        val rescan: () -> Unit = {
            if (idle) {
                m.scan()
                scanFiles()
            }
        }
        Row(Modifier.fillMaxWidth().height(58.dp).padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.mark), null, Modifier.width(43.dp))
            Spacer(Modifier.width(10.dp))
            Text("ZER0", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }, enabled = idle) {
                    Icon(Icons.Outlined.Settings, "Pengaturan", Modifier.size(30.dp))
                }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Mode: ${m.mode?.title}") },
                        { menu = false; changing = true }, enabled = ready || m.phase == Phase.ACCESS)
                    if (!manualMode) DropdownMenuItem({ Text(if (rows.size == m.selected.size) "Batalkan semua" else "Pilih semua") },
                        { menu = false; m.selectAll() }, enabled = ready)
                    DropdownMenuItem({ Text("Akses penggunaan") }, { menu = false; settings(null) }, enabled = ready || m.phase == Phase.ACCESS)
                    DropdownMenuItem({ Text("Cara manual") }, { menu = false; m.manual = true })
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val height = minOf(maxWidth * .84f, maxHeight * .50f)
            val limit = with(LocalDensity.current) { (height - 78.dp).coerceAtLeast(0.dp).toPx() }
            var offset by remember(limit, m.phase) { mutableFloatStateOf(0f) }
            val connection = remember(list, limit, m.phase) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (available.y > 0 && list.canScrollBackward) return Offset.Zero
                        val next = (offset - available.y).coerceIn(0f, limit)
                        val consumed = offset - next
                        offset = next
                        return Offset(0f, consumed)
                    }
                }
            }
            Column(Modifier.fillMaxSize().nestedScroll(connection), horizontalAlignment = Alignment.CenterHorizontally) {
                val cleaning = m.phase == Phase.CLEAN
                Gauge(height - with(LocalDensity.current) { offset.toDp() },
                    if (cleaning) bytes else m.total + fileBytes, if (cleaning) m.initial else m.total + fileBytes,
                    if (scanning) Phase.SCAN else if (cleaning) Phase.CLEAN else Phase.READY, rescan)
                LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
                    fileRows()
                    if (cacheOpen) item("cache-header") {
                        Row(Modifier.fillMaxWidth().height(58.dp).padding(start = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Cache aplikasi • ${sizeText(m.total)}", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Box {
                                IconButton(onClick = { sorting = true }) {
                                    Canvas(Modifier.size(25.dp).semantics { contentDescription = "Urutkan" }) {
                                        fun line(x: Float, y: Float, u: Float, v: Float) {
                                            drawLine(Color.White, Offset(x,y) * (size.width/24f),
                                                Offset(u,v) * (size.width/24f), size.width/16f, StrokeCap.Round)
                                        }
                                        line(2f,6f,12f,6f)
                                        line(2f,12f,10f,12f)
                                        line(2f,18f,8f,18f)
                                        line(18f,4f,18f,20f)
                                        for (x in listOf(15f,21f)) {
                                            line(x,7f,18f,4f)
                                            line(x,17f,18f,20f)
                                        }
                                    }
                                }
                                DropdownMenu(sorting, { sorting = false }) {
                                    listOf("Terbesar", "Terkecil", "Nama A–Z").forEachIndexed { i, name ->
                                        DropdownMenuItem({ Text(name) }, { sort = i; sorting = false })
                                    }
                                }
                            }
                        }
                        when (m.phase) {
                            Phase.ACCESS -> Text("Aktifkan akses penggunaan untuk memindai cache aplikasi.", color = muted)
                            Phase.READY -> if (rows.isEmpty()) Text("Tidak ada cache yang terdeteksi", color = muted)
                            else -> Unit
                        }
                    }
                    if (cacheOpen && (ready || m.phase == Phase.CLEAN)) {
                            items(rows, key = { it.pkg }) { item ->
                                val checked = item.pkg in m.selected
                                Row(Modifier.fillMaxWidth().semantics { if (!manualMode) selected = checked }.combinedClickable(enabled = ready,
                                    onClick = { if (manualMode) settings(item.pkg) else m.toggle(item.pkg) }, onLongClickLabel = "Info aplikasi",
                                    onLongClick = { settings(item.pkg) }).padding(horizontal = 8.dp).heightIn(min = 54.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Image(remember(item.icon) { item.icon.asImageBitmap() }, null, Modifier.size(36.dp))
                                    Spacer(Modifier.width(16.dp))
                                    Text(item.label, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(sizeText(item.bytes), color = muted, fontSize = 16.sp)
                                    Spacer(Modifier.width(20.dp))
                                    if (manualMode) Text("›", color = lime, fontSize = 24.sp) else Box(Modifier.size(25.dp).then(if (checked) Modifier.background(lime, CircleShape)
                                        else Modifier.border(1.5.dp, muted, CircleShape)), contentAlignment = Alignment.Center) {
                                        if (checked) Icon(Icons.Default.Check, "Dipilih", Modifier.size(18.dp), tint = dark)
                                    }
                                }
                                HorizontalDivider(Modifier.padding(start = 60.dp, end = 8.dp), thickness = .5.dp, color = Color(0xFF525456))
                            }
                        }
                    }
                }
            SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
        }
        if (!reviewing) Button(onClick = {
            when {
                m.phase == Phase.ACCESS -> settings(null)
                !cacheOpen && rows.isNotEmpty() -> cacheOpen = true
                rows.isEmpty() -> rescan()
                manualMode -> m.manual = true
                else -> confirm = true
            }
        }, enabled = idle && (m.phase == Phase.ACCESS || ready && (!cacheOpen || rows.isEmpty() || bytes > 0)),
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp).height(56.dp)) {
            Text(when (m.phase) {
                Phase.ACCESS -> "Aktifkan akses cache"
                Phase.CLEAN -> "Membersihkan…"
                Phase.SCAN -> "Memindai…"
                Phase.READY -> if (rows.isEmpty()) "Pindai ulang" else if (!cacheOpen) "Tinjau pilihan" else if (manualMode) "Cara hapus cache" else "Bersihkan cache ${sizeText(bytes)}"
            }, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
    }
    m.report?.let { CacheReport(it, m.reportNames) { m.report = null } }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Bersihkan ${m.selected.size} aplikasi?") },
        text = { Text("ZER0 akan membersihkan cache dengan root dan mengukur ulang hasilnya. Jika cache tersisa, ZER0 dapat mencoba lagi hingga dua kali. Aplikasi mungkin perlu mengunduh ulang konten.") },
        confirmButton = { TextButton({ confirm = false; m.clean() }) { Text("Bersihkan") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Batal") } })
    if (m.manual) AlertDialog(onDismissRequest = { m.manual = false },
        title = { Text("Pembersihan manual") },
        text = { Text("Pembersihan massal memerlukan root dan dukungan cache-only. Ketuk aplikasi di mode Non-root atau tekan lama di mode Root, buka Penyimpanan & cache, lalu pilih Hapus cache. Hindari Hapus penyimpanan.") },
        confirmButton = { TextButton({ m.manual = false }) { Text("Mengerti") } })
}

@Composable
private fun Gauge(side: Dp, bytes: Long, total: Long, phase: Phase, rescan: () -> Unit) {
    val scanning = phase == Phase.SCAN
    val value by animateFloatAsState(bytes.toFloat(), tween(if (phase == Phase.CLEAN) 280 else 430), label = "Ukuran")
    val progress = animateFloatAsState(if (total == 0L) 0f else bytes.toFloat() / total,
        tween(380), label = "Pilihan")
    val rotation = if (scanning) rememberInfiniteTransition(label = "Pindai").animateFloat(
        0f, 360f, infiniteRepeatable(tween(1450, easing = LinearEasing)), label = "Putaran") else null
    val compact = side < 200.dp * LocalDensity.current.fontScale
    Box(Modifier.size(side).padding(6.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2
            val count = 60
            for (i in 0 until count) {
                val angle = (i * 360f / count - 90f + (rotation?.value ?: 0f)) * PI / 180
                val axis = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                val color = when {
                    scanning -> lime.copy(alpha = .12f + .88f * i / count)
                    i < (progress.value * count).roundToInt() -> lime
                    else -> Color(0xFF56585B)
                }
                drawLine(color, center + axis * (radius * .89f), center + axis * (radius * .975f),
                    radius * .048f, StrokeCap.Round)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val label = if (phase == Phase.ACCESS) "—" else if (scanning) "…" else sizeText(if (value == bytes.toFloat()) bytes else value.toLong())
            val digits = label.substringBefore(' ')
            val font = (side.value * (if (compact) .105f else .143f) * minOf(1f, 4f / digits.length)).sp
            if (!compact || phase != Phase.READY) Row(verticalAlignment = Alignment.Bottom) {
                Text(digits, fontSize = font, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                    modifier = Modifier.alignByBaseline())
                if (!scanning && phase != Phase.ACCESS) Text(" " + label.substringAfter(' '), fontSize = font * .60f,
                    fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
            }
            if (!compact) Text(if (phase == Phase.CLEAN) "Cache pilihan" else if (scanning) "Memindai…" else "Total terdeteksi",
                color = muted, fontSize = (side.value * .059f).sp, fontWeight = FontWeight.Medium)
            if (phase == Phase.READY) {
                if (compact) IconButton(rescan) { Icon(Icons.Default.Refresh, "Scan ulang", tint = lime) }
                else OutlinedButton(onClick = rescan, border = BorderStroke(1.5.dp, lime),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Scan ulang", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun Intro(current: Mode?, proceed: (Mode) -> Unit) {
    var choice by remember { mutableStateOf(current) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 32.dp)) {
        Image(painterResource(R.drawable.mark), null, Modifier.width(64.dp))
        Spacer(Modifier.height(28.dp))
        Text("ZER0", fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
        Text("Pilih mode pembersihan", fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        Mode.entries.forEach { mode ->
            val active = choice == mode
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
            Surface(onClick = { choice = mode }, shape = shape,
                color = if (active) Color(0xFF30392B) else Color(0xFF2B2F33),
                border = BorderStroke(1.dp, if (active) lime else Color(0xFF464A4D)),
                modifier = Modifier.fillMaxWidth().semantics { selected = active }) {
                Row(Modifier.padding(18.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(mode.title, fontSize = 20.sp, color = if (active) lime else Color.White,
                            fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(mode.detail, color = muted, fontSize = 15.sp, lineHeight = 21.sp)
                    }
                    RadioButton(selected = active, onClick = null, modifier = Modifier.padding(start = 12.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        Text("Kedua mode memakai akses penggunaan untuk membaca ukuran cache. Kamu bisa mengganti mode di Pengaturan.",
            color = muted, fontSize = 14.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(28.dp))
        Button(onClick = { choice?.let(proceed) }, enabled = choice != null,
            modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text("Lanjutkan", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}

@Composable
private fun CacheReport(result: Map<String, Measurement>, names: Map<String, String>, close: () -> Unit) {
    val measured = result.values.filter { it.known }
    val before = measured.sumOf { it.before!! }
    val after = measured.sumOf { it.after!! }
    val issues = result.entries.filter { it.value.issue != null }
    AlertDialog(onDismissRequest = close,
        title = { Text("Hasil verifikasi cache") },
        text = {
            LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text("Cache pilihan terukur • ${measured.size}/${result.size} aplikasi")
                    if (measured.isNotEmpty()) {
                        Text("Awal: ${sizeText(before)}")
                        Text(if (after > before) "Bertambah: ${sizeText(after - before)}"
                            else "Berkurang: ${sizeText(before - after)}", fontWeight = FontWeight.Bold)
                        Text("Tersisa: ${sizeText(after)}")
                    }
                    Text("Nol terverifikasi: ${measured.count { it.after == 0L }}")
                    Text("Perintah gagal: ${result.values.count { it.failed }}")
                    if (measured.size < result.size)
                        Text("Pengukuran tidak lengkap tidak masuk total di atas. Jika ukuran akhir tidak terbaca, dashboard memakai angka sebelumnya.")
                }
                items(issues, key = { it.key }) { (pkg, value) ->
                    Text(names[pkg] ?: pkg, fontWeight = FontWeight.Bold)
                    Text("${value.issue} • ${value.before?.let(::sizeText) ?: "?"} → ${value.after?.let(::sizeText) ?: "?"}")
                }
                item { Text("Lingkaran dashboard juga mencakup berkas. Cache bisa terbentuk kembali saat aplikasi berjalan.") }
            }
        }, confirmButton = { TextButton(close) { Text("Tutup") } })
}
