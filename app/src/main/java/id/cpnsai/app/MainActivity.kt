package id.cpnsai.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import java.io.File
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.canhub.cropper.CropImageContract
import com.canhub.cropper.CropImageContractOptions
import com.canhub.cropper.CropImageOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import android.util.Base64
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CpnsAiScreen() }
    }
}

private val client = OkHttpClient.Builder().callTimeout(90, TimeUnit.SECONDS).build()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CpnsAiScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf(loadSavedApiKey(context)) }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var keyStatus by remember { mutableStateOf("API Key disimpan terenkripsi di perangkat.") }
    var answer by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ambil foto soal atau pilih dari galeri.") }
    var busy by remember { mutableStateOf(false) }
    var selectedImage by remember { mutableStateOf<Bitmap?>(null) }
    var showAiSettings by remember { mutableStateOf(false) }

    fun processImage(bitmap: Bitmap) {
        selectedImage = bitmap
        busy = true
        answer = ""
        status = "Membaca teks dari foto resolusi penuh..."
        scope.launch {
            try {
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val result = withContext(Dispatchers.IO) {
                    recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
                }
                question = result.textBlocks
                    .sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))
                    .joinToString("\n\n") { block ->
                        block.lines.sortedBy { it.boundingBox?.top ?: 0 }
                            .joinToString("\n") { line -> line.text }
                    }.trim()
                status = if (question.isBlank()) "Teks belum terbaca. Foto lebih dekat, terang, dan tidak miring." else "OCR selesai. Gemini akan mencocokkan teks dengan foto asli."
            } catch (e: Exception) {
                status = "Gagal membaca gambar: ${e.localizedMessage ?: "coba lagi"}"
            } finally { busy = false }
        }
    }

    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            val uri = cameraUri
            if (uri != null) try {
                val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bitmap != null) processImage(bitmap) else status = "Foto tidak dapat dibuka. Ulangi pemotretan."
            } catch (e: Exception) { status = "Gagal memuat foto: ${e.localizedMessage}" }
        }
    }
    val cropGalleryImage = rememberLauncherForActivityResult(CropImageContract()) { result ->
        if (result.isSuccessful) {
            val croppedUri = result.uriContent
            if (croppedUri != null) {
                try {
                    val bitmap = context.contentResolver.openInputStream(croppedUri)?.use { BitmapFactory.decodeStream(it) }
                    if (bitmap != null) processImage(bitmap) else status = "Hasil crop tidak dapat dibuka. Pilih gambar lagi."
                } catch (e: Exception) { status = "Gagal memuat hasil crop: ${e.localizedMessage ?: "coba lagi"}" }
            } else status = "Hasil crop kosong. Silakan pilih gambar lagi."
        } else {
            val error = result.error
            status = if (error != null) "Crop gambar gagal: ${error.localizedMessage ?: "coba lagi"}" else "Crop gambar dibatalkan."
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            status = "Atur area soal yang ingin dipindai..."
            cropGalleryImage.launch(CropImageContractOptions(uri, CropImageOptions()))
        }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF174EA6), secondary = Color(0xFF0F766E))) {
        Scaffold(topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (showAiSettings) "Pengaturan AI" else "CPNS AI", fontWeight = FontWeight.Bold)
                        Text(if (showAiSettings) "Kelola koneksi Google Gemini" else "Asisten belajar & pembahasan soal", style = MaterialTheme.typography.labelSmall)
                    }
                },
                navigationIcon = {
                    if (showAiSettings) IconButton(onClick = { showAiSettings = false }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    if (!showAiSettings) IconButton(onClick = { showAiSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Pengaturan AI")
                    }
                }
            )
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).background(Color(0xFFF5F7FB)).verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (showAiSettings) {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Koneksi Google Gemini", fontWeight = FontWeight.Bold, color = Color(0xFF174EA6))
                            Text("Masukkan Gemini API Key Anda untuk mengaktifkan analisis soal. Kunci disimpan terenkripsi hanya di perangkat ini.", style = MaterialTheme.typography.bodySmall, color = Color.DarkGray)
                            OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Gemini API Key") }, placeholder = { Text("Tempel API Key Gemini") }, visualTransformation = if (apiKeyVisible) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { TextButton(onClick = { apiKeyVisible = !apiKeyVisible }) { Text(if (apiKeyVisible) "Sembunyikan" else "Lihat") } })
                            Button(onClick = {
                                try {
                                    saveApiKey(context, apiKey.trim())
                                    keyStatus = if (apiKey.isBlank()) "API Key dihapus dari perangkat." else "API Key berhasil disimpan secara terenkripsi."
                                } catch (e: Exception) { keyStatus = "Gagal menyimpan API Key: ${e.localizedMessage ?: "coba lagi"}" }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Simpan API Key Gemini") }
                            OutlinedButton(onClick = {
                                apiKey = ""
                                saveApiKey(context, "")
                                keyStatus = "API Key dihapus dari perangkat."
                            }, modifier = Modifier.fillMaxWidth()) { Text("Hapus API Key") }
                            Text(keyStatus, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            Text("Dapatkan API Key melalui Google AI Studio. Jangan bagikan kunci ini kepada siapa pun.", style = MaterialTheme.typography.bodySmall, color = Color.DarkGray)
                        }
                    }
                } else {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Pemindai Soal", fontWeight = FontWeight.Bold, color = Color(0xFF174EA6), style = MaterialTheme.typography.titleLarge)
                        Text("Pindai soal dengan kamera atau unggah gambar dari galeri. OCR membaca teks dan Gemini memeriksa gambar untuk menghasilkan pembahasan.", style = MaterialTheme.typography.bodySmall, color = Color.DarkGray)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(onClick = {
                                try {
                                    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                                    val photo = File.createTempFile("cpns_scan_", ".jpg", dir)
                                    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", photo)
                                    cameraUri = uri
                                    camera.launch(uri)
                                } catch (e: Exception) { status = "Kamera gagal dibuka: ${e.localizedMessage}" }
                            }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.CameraAlt, null); Spacer(Modifier.width(6.dp)); Text("Kamera")
                            }
                            OutlinedButton(onClick = { gallery.launch("image/*") }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Image, null); Spacer(Modifier.width(6.dp)); Text("Galeri")
                            }
                        }
                        if (selectedImage != null) Text("Gambar soal dipilih", color = Color(0xFF0F766E), style = MaterialTheme.typography.labelMedium)
                        Text(status, style = MaterialTheme.typography.bodySmall, color = Color.DarkGray)
                    }
                }
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Hasil OCR · Teks soal", fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(value = question, onValueChange = { question = it }, modifier = Modifier.fillMaxWidth(), minLines = 5, placeholder = { Text("Hasil OCR akan muncul di sini. Anda juga bisa mengetik soal...") })
                        Button(onClick = {
                            if (question.isBlank()) { status = "Masukkan soal terlebih dahulu."; return@Button }
                            if (apiKey.isBlank()) { status = "Masukkan dan simpan API Key Gemini terlebih dahulu."; return@Button }
                            busy = true; answer = ""; status = "AI sedang menganalisis soal..."
                            scope.launch {
                                try {
                                    answer = askGemini(question, apiKey, selectedImage)
                                    status = "Pembahasan selesai."
                                } catch (e: Exception) {
                                    status = "Gagal menghubungi AI: ${e.localizedMessage ?: "periksa koneksi dan API Key Gemini"}"
                                } finally { busy = false }
                            }
                        }, enabled = !busy && question.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            else { Icon(Icons.Default.Send, null); Spacer(Modifier.width(8.dp)); Text("Pindai & jawab dengan Gemini") }
                        }
                    }
                }
                if (answer.isNotBlank()) {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Hasil pemindaian & pembahasan Gemini", fontWeight = FontWeight.Bold, color = Color(0xFF174EA6))
                            Spacer(Modifier.height(10.dp))
                            Text(answer, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Text("Gunakan sebagai sarana latihan. Verifikasi kembali jawaban dan pembahasan.", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                }
            }
        }
    }
}

private fun loadSavedApiKey(context: android.content.Context): String = try {
    val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    val prefs = EncryptedSharedPreferences.create(context, "cpns_ai_secure", masterKey, EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    prefs.getString("gemini_api_key", "").orEmpty()
} catch (_: Exception) { "" }

private fun saveApiKey(context: android.content.Context, key: String) {
    val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    val prefs = EncryptedSharedPreferences.create(context, "cpns_ai_secure", masterKey, EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    prefs.edit().putString("gemini_api_key", key).apply()
}

private suspend fun askGemini(question: String, apiKey: String, bitmap: Bitmap?): String = withContext(Dispatchers.IO) {
    val systemPrompt = "Anda adalah pemindai dan tutor soal yang teliti. Baca soal dari gambar dan teks OCR, lalu jawab dengan format rapi dan terstruktur dalam Bahasa Indonesia. Gunakan bagian: 1. SOAL TERBACA, 2. JAWABAN PALING TEPAT, 3. PEMBAHASAN LANGKAH DEMI LANGKAH, 4. ANALISIS PILIHAN JAWABAN (jika pilihan tersedia), 5. TIPS CEPAT. Untuk soal hitungan tampilkan rumus dan proses hitung. Jika gambar buram atau informasi tidak cukup, nyatakan dengan jujur dan jangan menebak. Jangan mengarang fakta atau regulasi."
    val userPrompt = "Baca gambar soal asli dengan teliti. Jadikan gambar sebagai sumber utama, bukan teks OCR. Cocokkan angka, simbol, tanda baca, dan pilihan jawaban. Koreksi OCR berdasarkan gambar. Jika bagian tidak terbaca, tulis [tidak terbaca], jangan menebak.\n\nHASIL OCR AWAL:\n$question"
    val userParts = org.json.JSONArray().put(JSONObject().put("text", userPrompt))
    if (bitmap != null) {
        val imageBytes = ByteArrayOutputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
            stream.toByteArray()
        }
        userParts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(imageBytes, Base64.NO_WRAP))))
    }
    val payload = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", systemPrompt))))
        .put("contents", org.json.JSONArray().put(JSONObject().put("role", "user").put("parts", userParts)))
        .put("generationConfig", JSONObject().put("temperature", 0.2).put("maxOutputTokens", 4096))
    val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
    val request = Request.Builder()
        .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent")
        .header("x-goog-api-key", apiKey.trim())
        .post(body)
        .build()
    client.newCall(request).execute().use { response ->
        val responseText = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            val message = try { JSONObject(responseText).getJSONObject("error").optString("message") } catch (_: Exception) { responseText.take(250) }
            throw IllegalStateException("Gemini ${response.code}: $message")
        }
        val json = JSONObject(responseText)
        val candidates = json.optJSONArray("candidates")
            ?: throw IllegalStateException("Gemini tidak mengembalikan kandidat jawaban.")
        if (candidates.length() == 0) throw IllegalStateException("Gemini tidak menghasilkan jawaban. Coba ubah soal.")
        val parts = candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        val output = buildString {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i)
                if (part != null) append(part.optString("text", ""))
            }
        }.trim()
        output.ifBlank { "Jawaban tidak tersedia. Silakan coba lagi." }
    }
}
