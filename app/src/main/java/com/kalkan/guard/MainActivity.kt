package com.kalkan.guard

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

private val Ink = Color(0xFF111A2D)
private val Navy = Color(0xFF101B31)
private val Teal = Color(0xFF37D6BC)
private val Muted = Color(0xFF8D9AB1)
private val Panel = Color(0xFF1A2740)
private val Page = Color(0xFF0B1324)

class MainActivity : ComponentActivity() {
    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) startProtection()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { KalkanApp(onStart = ::requestProtection, onStop = ::stopProtection) }
        window.decorView.post { handleShortcut(intent?.action) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcut(intent.action)
    }

    private fun handleShortcut(action: String?) {
        when (action) {
            ACTION_TILE_START -> if (!getSharedPreferences(Prefs.FILE, MODE_PRIVATE).getBoolean(Prefs.ACTIVE, false)) requestProtection()
            ACTION_WIDGET_TOGGLE -> {
                if (getSharedPreferences(Prefs.FILE, MODE_PRIVATE).getBoolean(Prefs.ACTIVE, false)) stopProtection() else requestProtection()
            }
        }
        setIntent(Intent(this, MainActivity::class.java))
    }

    private fun requestProtection() {
        val prepare = VpnService.prepare(this)
        if (prepare != null) vpnConsent.launch(prepare) else startProtection()
    }
    private fun startProtection() {
        val intent = Intent(this, DnsVpnService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }
    private fun stopProtection() {
        startService(Intent(this, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_STOP))
    }

    companion object {
        const val ACTION_TILE_START = "com.kalkan.guard.TILE_START"
        const val ACTION_WIDGET_TOGGLE = "com.kalkan.guard.WIDGET_TOGGLE"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KalkanApp(onStart: () -> Unit, onStop: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(Prefs.FILE, android.content.Context.MODE_PRIVATE) }
    var active by remember { mutableStateOf(prefs.getBoolean(Prefs.ACTIVE, false)) }
    var total by remember { mutableLongStateOf(prefs.getLong(Prefs.TOTAL, 0)) }
    var blocked by remember { mutableLongStateOf(prefs.getLong(Prefs.BLOCKED, 0)) }
    var logs by remember { mutableStateOf(prefs.getString(Prefs.LOGS, "").orEmpty().lines().filter { it.isNotBlank() }) }
    var dialog by remember { mutableStateOf("") }
    var resolver by remember { mutableStateOf(prefs.getString(Prefs.RESOLVER, "quad9") ?: "quad9") }
    var blockText by remember { mutableStateOf(prefs.getString(Prefs.BLOCKLIST, "").orEmpty()) }
    var allowText by remember { mutableStateOf(prefs.getString(Prefs.ALLOWLIST, "").orEmpty()) }
    var customDns by remember { mutableStateOf(prefs.getString(Prefs.CUSTOM_DNS, "1.1.1.1").orEmpty()) }
    val excluded = remember { mutableStateListOf<String>().apply { addAll(prefs.getStringSet(Prefs.EXCLUDED_APPS, emptySet()).orEmpty()) } }
    var apps by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var expanded by remember { mutableStateOf(false) }
    val appContext = context

    LaunchedEffect(Unit) {
        while (true) {
            active = prefs.getBoolean(Prefs.ACTIVE, false)
            total = prefs.getLong(Prefs.TOTAL, 0)
            blocked = prefs.getLong(Prefs.BLOCKED, 0)
            logs = prefs.getString(Prefs.LOGS, "").orEmpty().lines().filter { it.isNotBlank() }
            delay(1200)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(background = Page, surface = Panel, primary = Teal, onPrimary = Ink, onSurface = Color.White)) {
        Scaffold(containerColor = Page) { inner ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(inner).padding(horizontal = 20.dp),
                contentPadding = PaddingValues(top = 20.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(17.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Box(Modifier.size(44.dp).background(Brush.linearGradient(listOf(Teal, Color(0xFF2B9EBD))), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Shield, null, tint = Ink, modifier = Modifier.size(25.dp))
                            }
                            Column {
                                Text("KALKAN", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                                Text("DİJİTAL KORUMA", color = Muted, fontSize = 10.sp, letterSpacing = 1.7.sp)
                            }
                        }
                        IconButton(onClick = { dialog = "settings" }) {
                            Icon(Icons.Filled.Settings, "Ayarlar", tint = Color.White)
                        }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF1B3046), Color(0xFF152238))), RoundedCornerShape(26.dp)).padding(22.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(if (active) "Koruma etkin" else "Koruma hazır", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Text(if (active) "DNS reklam ve izleyici filtrelemesi açık" else "Tek dokunuşla cihaz genelinde DNS koruması", color = Muted, fontSize = 13.sp)
                            }
                            Box(Modifier.size(46.dp).background(if (active) Color(0x2937D6BC) else Color(0x22FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(if (active) Icons.Filled.VerifiedUser else Icons.Filled.Shield, null, tint = if (active) Teal else Muted)
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = { if (active) onStop() else onStart() },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (active) Color(0xFF29364E) else Teal, contentColor = if (active) Color.White else Ink)
                        ) {
                            Icon(if (active) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (active) "KORUMAYI DURDUR" else "KORUMAYI BAŞLAT", fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).background(if (active) Teal else Muted, CircleShape))
                            Spacer(Modifier.width(7.dp))
                            Text(if (active) "Yerel VPN bağlantısı kullanılıyor" else "Başlatınca Android VPN izni istenir", color = Muted, fontSize = 11.sp)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard("ENGELLENEN", blocked.toString(), Icons.Filled.Block, Modifier.weight(1f))
                        MetricCard("DNS İSTEĞİ", total.toString(), Icons.Filled.Language, Modifier.weight(1f))
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("HIZLI AYARLAR", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        TextButton(onClick = { dialog = "settings" }) { Text("Düzenle", color = Teal, fontSize = 12.sp) }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingRow(Icons.Filled.Dns, "Güvenli DNS", resolverName(resolver), onClick = { dialog = "dns" })
                        SettingRow(Icons.Filled.FilterAlt, "Filtre listeleri", "Engelleme ve izin listesi", onClick = { dialog = "lists" })
                        SettingRow(Icons.Filled.Apps, "Uygulama istisnaları", "${excluded.size} uygulama hariç", onClick = {
                            apps = queryLauncherApps(appContext)
                            dialog = "apps"
                        })
                    }
                }
                item {
                    Text("SON DNS ETKİNLİĞİ", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                }
                if (logs.isEmpty()) item {
                    Box(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(18.dp)) {
                        Text("Henüz etkinlik yok. Koruma başlatıldığında DNS sorguları burada görünür.", color = Muted, fontSize = 13.sp)
                    }
                } else items(logs.take(6)) { log ->
                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (log.startsWith("ENGELLENDİ")) Icons.Filled.Block else Icons.Filled.CheckCircle, null, tint = if (log.startsWith("ENGELLENDİ")) Color(0xFFFF8B83) else Teal, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(11.dp))
                        Text(log.substringAfter("·").trim(), color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.weight(1f))
                        Text(if (log.startsWith("ENGELLENDİ")) "Blok" else "İzin", color = Muted, fontSize = 10.sp)
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().background(Color(0xFF172239), RoundedCornerShape(18.dp)).padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Info, null, tint = Teal, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Bilmen gereken", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Kalkan, DNS üzerinden filtreleme yapar. VPN yalnızca DNS sorgularını işler; izin verilen sorgular seçtiğiniz DNS sağlayıcısına gider. Son alan adları etkinlik ekranı için cihazda tutulur. DNS-over-HTTPS kullanan uygulamalar ve uygulama içine gömülü reklamlar filtreyi aşabilir.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
                item { Text("KALKAN  •  SÜRÜM 1.0.0", color = Color(0xFF56637A), fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
        }

        when (dialog) {
            "dns" -> AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text("Güvenli DNS seç") },
                text = {
                    Column {
                        listOf("quad9" to "Quad9 • 9.9.9.9", "cloudflare" to "Cloudflare • 1.1.1.1", "google" to "Google • 8.8.8.8", "custom" to "Özel DNS adresi").forEach { (key, label) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = resolver == key, onClick = { resolver = key; prefs.edit().putString(Prefs.RESOLVER, key).apply() })
                                Text(label, fontSize = 14.sp)
                            }
                        }
                        if (resolver == "custom") {
                            OutlinedTextField(value = customDns, onValueChange = { customDns = it }, label = { Text("IPv4 adresi") }, singleLine = true)
                        }
                    }
                }, confirmButton = { TextButton(onClick = { prefs.edit().putString(Prefs.RESOLVER, resolver).putString(Prefs.CUSTOM_DNS, customDns.trim()).apply(); dialog = "" }) { Text("Tamam") } }
            )
            "lists" -> AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text("Filtre listeleri") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Her satıra bir alan adı yaz. Alt alan adları da eşleşir.", fontSize = 12.sp, color = Muted)
                        OutlinedTextField(blockText, { blockText = it }, label = { Text("Özel engelleme listesi") }, minLines = 3, maxLines = 5)
                        OutlinedTextField(allowText, { allowText = it }, label = { Text("İzin listesi (öncelikli)") }, minLines = 3, maxLines = 5)
                    }
                }, confirmButton = { TextButton(onClick = { prefs.edit().putString(Prefs.BLOCKLIST, blockText).putString(Prefs.ALLOWLIST, allowText).apply(); dialog = "" }) { Text("Kaydet") } },
                dismissButton = { TextButton(onClick = { dialog = "" }) { Text("İptal") } }
            )
            "apps" -> AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text("Uygulama istisnaları") },
                text = {
                    Column {
                        Text("Seçilen uygulamaların DNS sorguları Kalkan filtresinden geçmez.", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(Modifier.heightIn(max = 360.dp)) {
                            items(apps) { (packageName, label) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = excluded.contains(packageName), onCheckedChange = { checked -> if (checked) excluded.add(packageName) else excluded.remove(packageName) })
                                    Text(label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }, confirmButton = { TextButton(onClick = { prefs.edit().putStringSet(Prefs.EXCLUDED_APPS, excluded.toSet()).apply(); dialog = ""; if (active) { onStop(); android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ onStart() }, 500) } }) { Text("Kaydet") } },
                dismissButton = { TextButton(onClick = { dialog = "" }) { Text("İptal") } }
            )
            "settings" -> AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text("Kalkan hakkında") },
                text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("12 pratik araç", fontWeight = FontWeight.Bold)
                    listOf("Cihaz genelinde DNS filtreleme", "Reklam alan adı engelleme", "İzleyici alan adı engelleme", "Özel engelleme listesi", "Öncelikli izin listesi", "DNS etkinlik günlüğü", "Engellenen sorgu sayacı", "Quad9 / Cloudflare / Google DNS", "Uygulama bazlı istisnalar", "Tek dokunuşla VPN koruması", "Hızlı ayarlar panelinde Kalkan kutucuğu", "Ana ekran aç/kapat widget'ı").forEachIndexed { i, item ->
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Check, null, tint = Teal, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(8.dp)); Text("${i + 1}. $item", fontSize = 12.sp) }
                    }
                } },
                confirmButton = { TextButton(onClick = { dialog = "" }) { Text("Kapat") } }
            )
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Column(modifier.background(Panel, RoundedCornerShape(20.dp)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(title, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp)
            Icon(icon, null, tint = Teal, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(value, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Panel, shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(Color(0x2237D6BC), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Teal, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(subtitle, color = Muted, fontSize = 11.sp) }
            Icon(Icons.Filled.ChevronRight, null, tint = Muted)
        }
    }
}

private fun resolverName(key: String) = when (key) { "cloudflare" -> "Cloudflare · 1.1.1.1"; "google" -> "Google · 8.8.8.8"; "custom" -> "Özel DNS"; else -> "Quad9 · 9.9.9.9" }

@Suppress("DEPRECATION")
private fun queryLauncherApps(context: android.content.Context): List<Pair<String, String>> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return context.packageManager.queryIntentActivities(intent, 0).mapNotNull { info ->
        val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
        packageName to info.loadLabel(context.packageManager).toString()
    }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
}
