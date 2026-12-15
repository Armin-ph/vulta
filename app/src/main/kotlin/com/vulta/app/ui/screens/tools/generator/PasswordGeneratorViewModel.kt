package com.vulta.app.ui.screens.tools.generator

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.VultaApplication
import com.vulta.app.core.security.PasswordGenerator
import com.vulta.app.core.security.PasswordStrength
import com.vulta.app.core.security.Wordlist
import com.vulta.app.core.util.Logx
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GeneratorMode { RANDOM, PASSPHRASE }

data class GeneratorUiState(
    val mode: GeneratorMode = GeneratorMode.RANDOM,
    val options: PasswordGenerator.Options = PasswordGenerator.Options(),
    val passphrase: PasswordGenerator.PassphraseOptions = PasswordGenerator.PassphraseOptions(),
    val value: String = "",
    val strength: PasswordStrength.Result = PasswordStrength.estimate(""),
    /** اندازه‌ی واژه‌نامه — برای نمایش آنتروپی واقعی، نه ادعایی. */
    val wordlistSize: Int = 0,
    val wordlistFallback: Boolean = false
)

/**
 * سازندهٔ رمز.
 *
 * اصول:
 *  • هر تغییر گزینه **فوراً** دوباره تولید می‌کند (سند §۷٫۱۱) — دکمهٔ «تولید»
 *    فقط برای «یکی دیگر» است.
 *  • قدرت با [PasswordStrength] روی **خروجی واقعی** محاسبه می‌شود، نه از روی
 *    گزینه‌ها؛ بنابراین اگر واژه‌نامه گم شود و فهرست اضطراری کوچک‌تر باشد،
 *    همان عدد کوچک‌تر نشان داده می‌شود.
 *  • رمز تولیدشده فقط در حافظهٔ این ViewModel است؛ هیچ‌جا ذخیره/لاگ نمی‌شود.
 */
class PasswordGeneratorViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    /** Context ذخیره‌شده تا خواندن asset در هر بار تولید لازم نباشد. */
    private val context: android.content.Context = app.applicationContext

    private val _state = MutableStateFlow(GeneratorUiState())
    val state: StateFlow<GeneratorUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val words = runCatching { Wordlist.load(context) }.getOrDefault(emptyList())
            _state.update {
                it.copy(
                    wordlistSize = words.size,
                    wordlistFallback = words.size < EFF_SHORT_WORDS
                )
            }
            regenerate()
        }
    }

    fun setMode(mode: GeneratorMode) {
        _state.update { it.copy(mode = mode) }
        regenerate()
    }

    fun setLength(length: Int) {
        _state.update { it.copy(options = it.options.copy(length = length)) }
        regenerate()
    }

    fun toggleUppercase() {
        _state.update { it.copy(options = it.options.copy(uppercase = !it.options.uppercase)) }
        regenerate()
    }

    fun toggleLowercase() {
        _state.update { it.copy(options = it.options.copy(lowercase = !it.options.lowercase)) }
        regenerate()
    }

    fun toggleDigits() {
        _state.update { it.copy(options = it.options.copy(digits = !it.options.digits)) }
        regenerate()
    }

    fun toggleSymbols() {
        _state.update { it.copy(options = it.options.copy(symbols = !it.options.symbols)) }
        regenerate()
    }

    fun toggleAvoidAmbiguous() {
        _state.update {
            it.copy(options = it.options.copy(avoidAmbiguous = !it.options.avoidAmbiguous))
        }
        regenerate()
    }

    fun setWordCount(count: Int) {
        _state.update { it.copy(passphrase = it.passphrase.copy(words = count)) }
        regenerate()
    }

    fun setSeparator(separator: String) {
        // جداکننده‌ی خالی مجاز نیست؛ فاصله هم فقط یک نویسه
        val safe = separator.take(1).ifEmpty { "-" }
        _state.update { it.copy(passphrase = it.passphrase.copy(separator = safe)) }
        regenerate()
    }

    fun toggleCapitalize() {
        _state.update {
            it.copy(passphrase = it.passphrase.copy(capitalize = !it.passphrase.capitalize))
        }
        regenerate()
    }

    fun toggleAppendDigits() {
        _state.update {
            it.copy(passphrase = it.passphrase.copy(appendDigits = !it.passphrase.appendDigits))
        }
        regenerate()
    }

    fun toggleAppendSymbol() {
        _state.update {
            it.copy(passphrase = it.passphrase.copy(appendSymbol = !it.passphrase.appendSymbol))
        }
        regenerate()
    }

    /** تولید دوباره با گزینه‌های فعلی. */
    fun regenerate() {
        val snapshot = _state.value
        val produced = try {
            when (snapshot.mode) {
                GeneratorMode.RANDOM -> PasswordGenerator.generate(snapshot.options)
                GeneratorMode.PASSPHRASE -> {
                    val words = runCatching { Wordlist.load(context) }.getOrElse { emptyList() }
                    if (words.isEmpty()) "" else PasswordGenerator.passphrase(words, snapshot.passphrase)
                }
            }
        } catch (error: Throwable) {
            Logx.e("generator", error::class.simpleName ?: "unknown")
            ""
        }

        _state.update {
            it.copy(value = produced, strength = PasswordStrength.estimate(produced))
        }
    }

    /** کپی امن (۳۰ ثانیه) — از همان ClipboardGuard سراسری. */
    fun copy(label: String): Boolean {
        val value = _state.value.value
        if (value.isEmpty()) return false
        return graph.clipboardGuard.copySensitive(label, value)
    }

    private companion object {
        /** اندازهٔ فهرست کوتاه EFF — مبنای هشدار «فهرست کامل بارگذاری نشد». */
        const val EFF_SHORT_WORDS = 1296
    }
}
