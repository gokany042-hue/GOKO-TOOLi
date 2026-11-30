package com.cart3r.luatoolkit

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.luaj.vm2.Globals
import org.luaj.vm2.lib.jse.JsePlatform
import java.io.BufferedInputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private val Bg = Color(0xFF050505)
private val Panel = Color(0xFF151010)
private val Red = Color(0xFFFF3030)
private val Muted = Color(0xFFAAAAAA)

class MainActivity : ComponentActivity() {
    private var workspace: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        workspace = File(filesDir, "workspace").apply { mkdirs() }
        setContent { ToolkitScreen(
            onImport = { uri -> importArchive(uri) },
            onBuild = { uri -> buildArchive(uri) },
            onExtract = { uri -> extractArchive(uri) }
        ) }
    }

    private fun importArchive(uri: Uri): String {
        return try {
            val target = File(workspace, "imported.pak")
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Dosya açılamadı")
            "Arşiv alındı: ${target.name}. ZIP tabanlı PAK ise listeleme/çıkarma kullanılabilir."
        } catch (e: Exception) { "İçe aktarma hatası: ${e.message}" }
    }

    private fun extractArchive(uri: Uri): String {
        return try {
            val outDir = File(workspace, "extracted").apply { mkdirs() }
            var count = 0
            contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(BufferedInputStream(raw)).use { zip ->
                    var entry: ZipEntry? = zip.nextEntry
                    while (entry != null) {
                        val out = safeChild(outDir, entry.name)
                        if (entry.isDirectory) out.mkdirs()
                        else {
                            out.parentFile?.mkdirs()
                            out.outputStream().use { zip.copyTo(it) }
                            count++
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } ?: error("Dosya açılamadı")
            "Çıkarma tamamlandı: $count dosya. Konum: ${outDir.name}"
        } catch (e: Exception) { "Çıkarma başarısız: ${e.message}. Bu işlem yalnızca ZIP tabanlı, şifresiz arşivleri destekler." }
    }

    private fun safeChild(root: File, name: String): File {
        val rootPath = root.canonicalPath + File.separator
        val child = File(root, name).canonicalFile
        require(child.path.startsWith(rootPath)) { "Güvensiz arşiv yolu engellendi" }
        return child
    }

    private fun buildArchive(uri: Uri): String {
        return try {
            val source = File(workspace, "extracted")
            require(source.exists()) { "Önce bir ZIP tabanlı PAK çıkarın veya extracted klasörüne dosya ekleyin." }
            contentResolver.openOutputStream(uri)?.use { output ->
                ZipOutputStream(output).use { zip ->
                    source.walkTopDown().filter { it.isFile }.forEach { file ->
                        val relative = file.relativeTo(source).invariantSeparatorsPath
                        zip.putNextEntry(ZipEntry(relative))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            } ?: error("Hedef dosya oluşturulamadı")
            "ZIP tabanlı PAK arşivi oluşturuldu."
        } catch (e: Exception) { "Paketleme hatası: ${e.message}" }
    }
}

@Composable
private fun ToolkitScreen(
    onImport: (Uri) -> String,
    onBuild: (Uri) -> String,
    onExtract: (Uri) -> String
) {
    var tab by remember { mutableStateOf("Dashboard") }
    var code by remember { mutableStateOf("print('Hello from Lua Toolkit')") }
    var output by remember { mutableStateOf("Hazır.") }
    var archiveUri by remember { mutableStateOf<Uri?>(null) }

    val openPak = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            archiveUri = uri
            output = onImport(uri)
        }
    }
    val extractPak = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) output = onExtract(uri)
    }
    val savePak = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> if (uri != null) output = onBuild(uri) }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Red, background = Bg, surface = Panel, onBackground = Color.White,
        onSurface = Color.White
    )) {
        Column(Modifier.fillMaxSize().background(Bg).padding(16.dp)) {
            Text("GÖKØ TOOL", color = Red, fontSize = 23.sp)
            Text("LUA • PAK • APK WORKSPACE  •  v1.0", color = Muted, fontSize = 10.sp)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Dashboard", "Lua REPL", "PAK Tools").forEach { item ->
                    Button(onClick = { tab = item }, colors = ButtonDefaults.buttonColors(
                        containerColor = if (tab == item) Red else Panel
                    ), modifier = Modifier.weight(1f)) {
                        Text(item, fontSize = 10.sp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            when (tab) {
                "Dashboard" -> {
                    Text("GÖKØ TOOL / SYSTEM OVERVIEW", color = Red)
                    Spacer(Modifier.height(8.dp))
                    PanelCard("Lua REPL", "Lua kodunu uygulama içinde çalıştır.")
                    PanelCard("PAK Tools", "ZIP tabanlı PAK dosyalarını incele, çıkar ve yeniden paketle.")
                    PanelCard("Lua Editor", "Kodunu düzenle ve test et.")
                    Text("Güvenlik: Arşiv yolları doğrulanır; ZIP dışındaki özel PAK biçimleri desteklenmez.", color = Muted, fontSize = 11.sp)
                }
                "Lua REPL" -> {
                    Text("LUA EDITOR / REPL", color = Red)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = code, onValueChange = { code = it },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        label = { Text("Lua source") },
                        minLines = 10,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Red, unfocusedBorderColor = Muted,
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        output = try {
                            val globals: Globals = JsePlatform.standardGlobals()
                            globals.load(code, "editor").call()
                            "Lua kodu tamamlandı."
                        } catch (e: Exception) { "Lua hatası: ${e.message}" }
                    }, modifier = Modifier.fillMaxWidth()) { Text("RUN LUA") }
                    Text(output, color = Muted, fontSize = 12.sp)
                }
                else -> {
                    Text("PAK ARCHIVE TOOLS", color = Red)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { openPak.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("PAK / ZIP DOSYASI SEÇ")
                    }
                    Button(onClick = { extractPak.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("ZIP TABANLI PAK ÇIKAR")
                    }
                    Button(onClick = { savePak.launch("rebuilt.pak") }, modifier = Modifier.fillMaxWidth()) {
                        Text("WORKSPACE'İ PAK OLARAK PAKETLE")
                    }
                    Text("Not: Bu ilk sürüm yalnızca ZIP biçimindeki arşivleri işler. Şifre kırma, oyun koruması atlatma veya bilinmeyen özel PAK formatlarını çözme içermez.", color = Muted, fontSize = 11.sp)
                    Text(output, color = Color.White, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("GÖKØ TOOL • LOCAL WORKSPACE", color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun PanelCard(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).background(Panel, RoundedCornerShape(12.dp)).padding(14.dp)) {
        Text(title, color = Red)
        Text(body, color = Muted, fontSize = 12.sp)
    }
}
