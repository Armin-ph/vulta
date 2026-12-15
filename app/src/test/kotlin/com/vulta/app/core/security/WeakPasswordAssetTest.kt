package com.vulta.app.core.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/**
 * بررسی خودِ فایل asset — معیار پذیرش فاز ۷:
 * «لیست ۱۰۰۰ رمز حجم < ۲۰KB».
 *
 * چرا این تست؟ چون asset تنها جایی است که می‌تواند بی‌صدا خراب شود (خطای
 * کپی/کدگذاری) و هیچ تست دیگری آن را نمی‌بیند. اینجا مستقیم از دیسک خوانده
 * می‌شود، نه از Context.
 */
class WeakPasswordAssetTest {

    private fun assetFile(): File {
        val candidates = listOf(
            File("src/main/assets/${WeakPasswordList.ASSET_NAME}"),
            File("app/src/main/assets/${WeakPasswordList.ASSET_NAME}")
        )
        val found = candidates.firstOrNull { it.isFile }
        assertThat(found).isNotNull()
        return found!!
    }

    @Test
    fun assetExistsAndIsUnderSizeLimit() {
        val file = assetFile()
        assertThat(file.length()).isGreaterThan(2_000L)
        // سقف PRD: ۲۰KB
        assertThat(file.length()).isLessThan(20 * 1024L)
    }

    @Test
    fun assetHasAThousandUsableEntries() {
        val lines = assetFile().readLines(Charsets.UTF_8)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        assertThat(lines).hasSize(WeakPasswordList.EXPECTED_SIZE)
        // هیچ خطی نباید فاصله یا نویسهٔ غیر ASCII داشته باشد
        assertThat(lines.count { line -> line.any { it.code > 126 || it.code < 32 } })
            .isEqualTo(0)
        assertThat(lines.count { it.contains(' ') }).isEqualTo(0)
    }

    @Test
    fun assetHasNoBomAndParsesIntoTheList() {
        val bytes = assetFile().readBytes()
        assertThat(bytes.isNotEmpty()).isTrue()
        // BOM باید نباشد؛ وگرنه اولین ورودی با \uFEFF آلوده می‌شود
        assertThat(bytes[0] == 0xEF.toByte()).isFalse()

        val list = WeakPasswordList.parse(assetFile().readLines(Charsets.UTF_8).asSequence())
        assertThat(list.size).isAtLeast(900)
        assertThat(list.contains("password")).isTrue()
        assertThat(list.contains("123456")).isTrue()
        assertThat(list.contains("qwerty")).isTrue()
    }

    @Test
    fun assetFlagsTheUsualSuspectsButNotStrongPasswords() {
        val list = WeakPasswordList.parse(assetFile().readLines(Charsets.UTF_8).asSequence())
        assertThat(list.contains("Password123")).isTrue()
        assertThat(list.contains("letmein")).isTrue()
        assertThat(list.contains("kR7#mQ2xL9\$vN4pW")).isFalse()
        assertThat(list.contains("acorn-blade-cider-eagle-flint")).isFalse()
    }
}
