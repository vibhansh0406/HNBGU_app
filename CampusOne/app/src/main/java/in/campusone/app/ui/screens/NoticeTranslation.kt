package `in`.campusone.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import `in`.campusone.app.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

/**
 * Presents the canonical notice unchanged for English users.
 *
 * Hindi users get an on-device English -> Hindi translation. Original notice
 * data is never overwritten or uploaded, and translation never calls the
 * CampusOne AI-provider router. The translation model is downloaded only when
 * a Hindi user opens an English notice, and only over Wi-Fi.
 */
@Composable
internal fun NoticeLocalizedContent(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    sourceExcerpt: Boolean = false,
    afterTitle: @Composable () -> Unit = {}
) {
    val isHindi = LocalConfiguration.current.locales[0]?.language == "hi"
    val context = androidx.compose.ui.platform.LocalContext.current
    var original by remember(title, body, isHindi) { mutableStateOf(false) }
    var lowSpace by remember(title, body, isHindi) { mutableStateOf(false) }
    var translatedContent by remember(title, body, isHindi) {
        mutableStateOf<Pair<String, String>?>(null)
    }
    var isTranslating by remember(title, body, isHindi) {
        mutableStateOf(false)
    }

    LaunchedEffect(title, body, isHindi) {
        translatedContent = null
        if (!isHindi || (title.isBlank() && body.isBlank())) {
            isTranslating = false
            return@LaunchedEffect
        }

        // Already-Hindi notices remain untouched; never translate them twice.
        val combinedText = "$title\n$body"
        if (combinedText.any { it in '\u0900'..'\u097F' }) {
            isTranslating = false
            return@LaunchedEffect
        }

        isTranslating = true
        try {
            val identifier = LanguageIdentification.getClient()
            val sourceLanguage = try {
                identifier.identifyLanguage(combinedText.take(4000)).await()
            } finally {
                identifier.close()
            }

            // Only confidently identified English content is translated.
            // Unknown or other-language content is shown in its original form.
            if (sourceLanguage != "en") return@LaunchedEffect

            val options = TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.HINDI)
                .build()
            val translator = Translation.getClient(options)
            try {
                // A previously installed model works offline even when storage is low.
                // Never start a new model download below the image cache reserve.
                val hasSpace = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.cacheDir.usableSpace > `in`.campusone.app.DeviceBudget.FREE_RESERVE
                }
                if (hasSpace) {
                    translator.downloadModelIfNeeded(
                        DownloadConditions.Builder().requireWifi().build()
                    ).await()
                } else {
                    lowSpace = true
                }
                val translatedTitle = if (title.isBlank()) "" else translator.translate(title).await()
                val translatedBody = if (body.isBlank()) "" else translator.translate(body).await()
                translatedContent = translatedTitle to translatedBody
            } finally {
                translator.close()
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Translation is an enhancement, never a reason to hide the official notice.
            translatedContent = null
        } finally {
            isTranslating = false
        }
    }

    val translated = if (original) null else translatedContent
    Column(modifier = modifier.fillMaxWidth()) {
        if (translatedContent != null) {
            androidx.compose.material3.TextButton(onClick = { original = !original }) {
                Text(stringResource(if (original) R.string.river_read_hindi else R.string.river_original))
            }
            if (!original) Text(stringResource(R.string.notice_translation_local),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        } else if (isHindi && isTranslating) {
            Text(
                text = stringResource(R.string.notice_translation_loading),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        } else if (lowSpace) {
            Text(stringResource(R.string.river_translation_storage), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Text(
            text = translated?.first ?: title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        afterTitle()
        if (body.isNotBlank()) {
            if (sourceExcerpt) Text(
                text = stringResource(R.string.owner_notice_excerpt),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 16.dp)
            )
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(
                    text = translated?.second ?: body,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = if (sourceExcerpt) 4.dp else 12.dp)
                )
            }
        }
    }
}
