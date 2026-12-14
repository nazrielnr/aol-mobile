package com.aol.moneytracker.presentation.screens.camera

import com.aol.moneytracker.presentation.components.ControlHeight
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.shape.CircleShape
import com.aol.moneytracker.presentation.components.liquidTouch
import android.app.DatePickerDialog
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.R
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.UniversalBackButton
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ReceiptFields(
    val merchant: String,
    val amount: Long,
    val dateMillis: Long,
    val rawText: String
)

@Composable
fun ReceiptCameraScreen(
    onBackClick: () -> Unit,
    onSaveReceipt: (
        title: String,
        amount: Long,
        type: TransactionType,
        categoryId: String,
        note: String,
        dateMillis: Long
    ) -> Unit
) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var merchant by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var rawText by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")) }

    fun applyOcr(image: InputImage, preview: Bitmap? = null) {
        isProcessing = true
        errorMessage = null
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val fields = parseReceipt(result.text)
                bitmap = preview
                rawText = fields.rawText
                merchant = fields.merchant
                amountText = fields.amount.takeIf { it > 0 }?.toString().orEmpty()
                dateMillis = fields.dateMillis
                if (fields.rawText.isBlank()) errorMessage = "Teks struk tidak terbaca. Coba foto yang lebih jelas."
            }
            .addOnFailureListener {
                errorMessage = "Struk gagal dibaca. Coba pilih gambar lain."
            }
            .addOnCompleteListener {
                isProcessing = false
                recognizer.close()
            }
    }

    val scope = rememberCoroutineScope()
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) scope.launch {
            isProcessing = true
            // Opening the file decodes the whole picture, too slow for the main thread.
            runCatching { withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) } }
                .onSuccess { applyOcr(it) }
                .onFailure {
                    isProcessing = false
                    errorMessage = "Gambar tidak dapat dibuka."
                }
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { captured ->
        if (captured != null) {
            bitmap = captured
            applyOcr(InputImage.fromBitmap(captured, 0), captured)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UniversalBackButton(onClick = onBackClick)
            Text(
                text = stringResource(R.string.receipt_title),
                modifier = Modifier.padding(start = 14.dp),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        }
        Text(
            text = stringResource(R.string.receipt_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = stringResource(R.string.cd_receipt_preview),
                modifier = Modifier.fillMaxWidth().height(220.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f).height(ControlHeight).liquidTouch(CircleShape), enabled = !isProcessing
            ) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                Text(" Galeri")
            }
            Button(onClick = {
                // Some devices and emulators have no camera app at all.
                runCatching { cameraLauncher.launch(null) }
                    .onFailure { errorMessage = "Aplikasi kamera tidak tersedia. Pilih dari galeri." }
            }, modifier = Modifier.weight(1f).height(ControlHeight).liquidTouch(CircleShape), enabled = !isProcessing) {
                Icon(Icons.Default.CameraAlt, contentDescription = null)
                Text(" Foto")
            }
        }
        if (isProcessing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.receipt_reading))
            }
        }
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (rawText.isNotBlank()) {
            Text(stringResource(R.string.receipt_review), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = merchant, onValueChange = { merchant = it },
                label = { Text(stringResource(R.string.receipt_merchant)) },
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            OutlinedTextField(
                value = amountText, onValueChange = { amountText = it.filter(Char::isDigit) },
                label = { Text(stringResource(R.string.add_tx_amount_label)) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            OutlinedButton(modifier = Modifier.height(ControlHeight).liquidTouch(CircleShape), onClick = {
                val calendar = Calendar.getInstance().apply { timeInMillis = dateMillis }
                DatePickerDialog(
                    context,
                    { _, year, month, day ->
                        dateMillis = Calendar.getInstance().apply {
                            set(year, month, day, 12, 0, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    },
                    calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)
                ).show()
            }) { Text(stringResource(R.string.receipt_date, dateFormatter.format(Date(dateMillis)))) }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val amount = amountText.toLongOrNull() ?: return@Button
                    val normalizedMerchant = merchant.lowercase(Locale.ROOT)
                    val categoryId = when {
                        listOf("grab", "gojek", "gocar", "bluebird", "bensin", "shell", "pertamina", "parkir", "tol").any(normalizedMerchant::contains) -> "transport"
                        listOf("supermarket", "market", "mall", "tokopedia", "shopee", "indomaret", "alfamart").any(normalizedMerchant::contains) -> "shopping"
                        listOf("restaurant", "resto", "cafe", "coffee", "kopi", "bakso", "warung", "food").any(normalizedMerchant::contains) -> "food"
                        else -> "other_expense"
                    }
                    onSaveReceipt(
                        merchant.trim().ifBlank { "Transaksi dari struk" }, amount,
                        TransactionType.EXPENSE, categoryId, rawText, dateMillis
                    )
                },
                modifier = Modifier.fillMaxWidth().height(ControlHeight).liquidTouch(CircleShape),
                enabled = merchant.isNotBlank() && (amountText.toLongOrNull() ?: 0L) > 0L
            ) { Text(stringResource(R.string.receipt_save)) }
        }
    }
}

private fun parseReceipt(raw: String): ReceiptFields {
    val lines = raw.lines().map(String::trim).filter(String::isNotBlank)
    val ignoreMerchant = listOf("struk", "receipt", "invoice", "tanggal", "alamat", "kasir", "cashier", "no.", "telp")
    val merchant = lines.firstOrNull { line ->
        line.any(Char::isLetter) && line.length in 3..48 && ignoreMerchant.none { line.contains(it, true) }
    }.orEmpty()

    val moneyRegex = Regex("(?i)(?:rp\\.?\\s*)?([0-9][0-9.,\\s]{2,})")
    val candidates = lines.flatMap { line ->
        moneyRegex.findAll(line).mapNotNull { match ->
            val digits = match.groupValues[1].filter(Char::isDigit)
            digits.toLongOrNull()?.takeIf { it >= 100L }?.let { amount ->
                amount to line.lowercase(Locale.ROOT)
            }
        }.toList()
    }
    val totalHints = listOf("total", "grand total", "jumlah", "tagihan", "dibayar", "payment")
    val amount = candidates.firstOrNull { (_, line) -> totalHints.any(line::contains) }?.first
        ?: candidates.maxOfOrNull { it.first } ?: 0L

    val datePatterns = listOf(
        Regex("\\b(\\d{1,2})[/-](\\d{1,2})[/-](\\d{2,4})\\b"),
        Regex("\\b(\\d{4})-(\\d{1,2})-(\\d{1,2})\\b")
    )
    var dateMillis = System.currentTimeMillis()
    for (line in lines) {
        val match = datePatterns[0].find(line)
        if (match != null) {
            val day = match.groupValues[1].toIntOrNull() ?: continue
            val month = match.groupValues[2].toIntOrNull()?.minus(1) ?: continue
            var year = match.groupValues[3].toIntOrNull() ?: continue
            if (year < 100) year += 2000
            val calendar = Calendar.getInstance().apply { set(year, month, day, 12, 0, 0) }
            dateMillis = calendar.timeInMillis
            break
        }
        val iso = datePatterns[1].find(line)
        if (iso != null) {
            val calendar = Calendar.getInstance().apply {
                set(iso.groupValues[1].toInt(), iso.groupValues[2].toInt() - 1, iso.groupValues[3].toInt(), 12, 0, 0)
            }
            dateMillis = calendar.timeInMillis
            break
        }
    }
    return ReceiptFields(merchant, amount, dateMillis, raw.trim())
}
