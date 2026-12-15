package com.vulta.app.core.security

import java.security.SecureRandom
import kotlin.math.ln

/**
 * تولید رمز و عبارت عبور.
 *
 * دو حالت:
 *  • **تصادفی** ([Options]) — رمز از مجموعه‌های انتخاب‌شده.
 *  • **عبارت عبور** ([passphrase]) — کلمات واژه‌نامهٔ EFF با جداکننده.
 *
 * قواعد پیاده‌سازی که عوض نمی‌شوند:
 *  • `SecureRandom` تنها منبع تصادفی. هرگز `Random`.
 *  • از هر مجموعهٔ فعال **حداقل یک** نویسه تضمین می‌شود، بعد کل طول شافل می‌شود.
 *  • هیچ نویسه‌ای بیرون مجموعهٔ انتخاب‌شده نمی‌آید (انتخاب دستی بدون bias).
 *  • طول واقعیِ خروجی همیشه همان چیزی است که کاربر خواسته (کلمه‌ی اضافه/کم نه).
 *
 * آنتروپی واقعی را [PasswordStrength] تخمین می‌زند، نه اینجا — یک منبع حقیقت.
 */
object PasswordGenerator {

    const val MIN_LENGTH = 8
    const val MAX_LENGTH = 128
    const val DEFAULT_LENGTH = 20

    const val MIN_WORDS = 3
    const val MAX_WORDS = 12
    const val DEFAULT_WORDS = 6

    private const val LOWERCASE = "abcdefghijklmnopqrstuvwxyz"
    private const val UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#\$%^&*()-_=+[]{};:,.?/"

    /** نویسه‌های اشتباه‌شدنی: 0/O، 1/l/I، 5/S، 2/Z، 8/B. */
    private val AMBIGUOUS = setOf('0', 'O', 'o', '1', 'l', 'I', '5', 'S', 's', 'Z', '2', 'B', '8')

    private val random = SecureRandom()

    /** گزینه‌های تولید رمز تصادفی. */
    data class Options(
        val length: Int = DEFAULT_LENGTH,
        val uppercase: Boolean = true,
        val lowercase: Boolean = true,
        val digits: Boolean = true,
        val symbols: Boolean = true,
        val avoidAmbiguous: Boolean = false
    ) {
        val activeSets: Int
            get() = listOf(uppercase, lowercase, digits, symbols).count { it }
    }

    /** گزینه‌های عبارت عبور. */
    data class PassphraseOptions(
        val words: Int = DEFAULT_WORDS,
        val separator: String = "-",
        val capitalize: Boolean = false,
        val appendDigits: Boolean = false,
        val appendSymbol: Boolean = false
    )

    // ------------------------------------------------------------------
    // رمز تصادفی
    // ------------------------------------------------------------------

    fun generate(
        length: Int = DEFAULT_LENGTH,
        useUpper: Boolean = true,
        useLower: Boolean = true,
        useDigits: Boolean = true,
        useSymbols: Boolean = true,
        avoidAmbiguous: Boolean = false
    ): String = generate(
        Options(
            length = length,
            uppercase = useUpper,
            lowercase = useLower,
            digits = useDigits,
            symbols = useSymbols,
            avoidAmbiguous = avoidAmbiguous
        )
    )

    fun generate(options: Options): String {
        val safeLength = options.length.coerceIn(MIN_LENGTH, MAX_LENGTH)

        val sets = buildList {
            if (options.lowercase) add(filter(LOWERCASE, options.avoidAmbiguous))
            if (options.uppercase) add(filter(UPPERCASE, options.avoidAmbiguous))
            if (options.digits) add(filter(DIGITS, options.avoidAmbiguous))
            if (options.symbols) add(SYMBOLS)
        }.filter { it.isNotEmpty() }

        // هیچ مجموعه‌ای فعال نیست: به‌جای رمز خالی، حروف کوچک بده
        if (sets.isEmpty()) return buildFrom(listOf(LOWERCASE), safeLength)
        return buildFrom(sets, safeLength)
    }

    private fun buildFrom(sets: List<String>, length: Int): String {
        val chars = CharArray(length)
        var index = 0

        // تضمین حداقل یک نویسه از هر مجموعه
        for (set in sets) {
            if (index >= length) break
            chars[index++] = set[random.nextInt(set.length)]
        }

        val all = sets.joinToString("")
        while (index < length) {
            chars[index++] = all[random.nextInt(all.length)]
        }

        // Fisher–Yates تا نویسه‌های تضمینی همیشه اول نمانند
        for (i in chars.indices.reversed()) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    private fun filter(source: String, avoidAmbiguous: Boolean): String =
        if (!avoidAmbiguous) source else source.filterNot { it in AMBIGUOUS }

    // ------------------------------------------------------------------
    // عبارت عبور
    // ------------------------------------------------------------------

    /**
     * عبارت عبور از واژه‌نامه.
     * @param words فهرست غیرخالی کلمات (مثلاً ۱۲۹۶ کلمهٔ EFF). کلمات تکراری
     *        مجاز نیستند و در [Wordlist] تضمین شده‌اند.
     */
    fun passphrase(words: List<String>, options: PassphraseOptions = PassphraseOptions()): String {
        require(words.size >= 16) { "wordlist too small" }
        val count = options.words.coerceIn(MIN_WORDS, MAX_WORDS)
        val separator = options.separator

        val picked = ArrayList<String>(count)
        repeat(count) {
            var word = words[random.nextInt(words.size)]
            if (options.capitalize) {
                word = word.replaceFirstChar { it.uppercaseChar() }
            }
            picked += word
        }

        val base = picked.joinToString(separator)
        val suffix = StringBuilder()
        if (options.appendDigits) {
            // ۰–۹۹ به شکل دو‌رقمی ثابت تا طول قابل پیش‌بینی بماند
            suffix.append(random.nextInt(100).toString().padStart(2, '0'))
        }
        if (options.appendSymbol) {
            val symbolSet = "!@#\$%^&*-_=+"
            suffix.append(symbolSet[random.nextInt(symbolSet.length)])
        }
        return base + suffix
    }

    // ------------------------------------------------------------------
    // آنتروپی (برای نمایش «~X bits» قبل از تخمین دقیق‌تر)
    // ------------------------------------------------------------------

    /** آنتروپی نظری رمز تصادفی: طول × log2(اندازهٔ الفبا). */
    fun randomEntropyBits(options: Options): Double {
        val alphabet =
            (if (options.lowercase) 26 else 0) +
                (if (options.uppercase) 26 else 0) +
                (if (options.digits) 10 else 0) +
                (if (options.symbols) SYMBOLS.length else 0)
        if (alphabet <= 1) return 0.0
        val effective = if (options.avoidAmbiguous) (alphabet * 0.8) else alphabet.toDouble()
        return options.length.coerceIn(MIN_LENGTH, MAX_LENGTH) * (ln(effective) / ln(2.0))
    }

    /** آنتروپی عبارت عبور: تعداد کلمه × log2(اندازهٔ واژه‌نامه) + پسوندها. */
    fun passphraseEntropyBits(wordlistSize: Int, options: PassphraseOptions): Double {
        if (wordlistSize < 2) return 0.0
        val perWord = ln(wordlistSize.toDouble()) / ln(2.0)
        var bits = options.words.coerceIn(MIN_WORDS, MAX_WORDS) * perWord
        if (options.appendDigits) bits += ln(100.0) / ln(2.0)
        if (options.appendSymbol) bits += ln(12.0) / ln(2.0)
        return bits
    }
}
