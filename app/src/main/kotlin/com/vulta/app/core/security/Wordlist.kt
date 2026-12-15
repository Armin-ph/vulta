package com.vulta.app.core.security

import android.content.Context
import java.util.Locale

/**
 * واژه‌نامهٔ عبارت عبور — فهرست کوتاه EFF (۱۲۹۶ کلمه، ~۱۰٫۳۴ بیت بر کلمه).
 *
 * چرا EFF short list؟ کلماتش کوتاه، رایج و بدون ابهام املایی‌اند و همه با
 * صفحه‌کلید لاتین تایپ می‌شوند — برای اپ فارسی‌محور هم قابل استفاده‌اند چون
 * عبارت عبور معمولاً روی دستگاه دیگری تایپ می‌شود.
 *
 * فایل در `assets/eff_short_wordlist_1.txt` است (یک کلمه در هر خط، بدون شماره‌ی
 * تاس). اگر asset نبود/خراب بود، [FALLBACK] استفاده می‌شود تا تولید رمز
 * **هرگز** کرش نکند — ولی آن‌وقت آنتروپی کمتر است و UI همان عدد واقعی را
 * نشان می‌دهد (هیچ عددی جعل نمی‌شود).
 */
object Wordlist {

    private const val ASSET_NAME = "eff_short_wordlist_1.txt"

    @Volatile
    private var cached: List<String>? = null

    fun load(context: Context): List<String> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val words = readAsset(context) ?: FALLBACK
            cached = words
            return words
        }
    }

    /** برای تست‌ها و مسیرهای بدون Context. */
    fun knownSize(context: Context): Int = load(context).size

    private fun readAsset(context: Context): List<String>? = runCatching {
        context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.map { it.trim() }
                .filter { line -> line.isNotEmpty() && line.all { it in 'a'..'z' || it == '-' } }
                .map { it.lowercase(Locale.ROOT) }
                .distinct()
                .toList()
        }.takeIf { it.size >= 256 }
    }.getOrNull()

    /**
     * فهرست اضطراری — کوچک ولی معتبر. اگر روزی asset گم شود، عبارت عبور
     * ساخته می‌شود ولی برچسب قدرت از حد واقعی بالاتر نمی‌رود.
     */
    private val FALLBACK = listOf(
        "acorn", "amber", "anchor", "apple", "arrow", "aspen", "atlas", "autumn",
        "badge", "baker", "bamboo", "banjo", "barley", "basket", "beacon", "beetle",
        "bison", "blanket", "blossom", "border", "bottle", "bramble", "breeze", "bridge",
        "bronze", "bubble", "bucket", "buffalo", "bundle", "butter", "cabin", "cactus",
        "camera", "candle", "canopy", "canyon", "carbon", "carrot", "castle", "cedar",
        "cello", "chalk", "cherry", "chimney", "cinnamon", "circle", "citrus", "clover",
        "cobalt", "coconut", "coffee", "comet", "compass", "copper", "coral", "cotton",
        "cricket", "crystal", "daisy", "dapper", "delta", "denim", "desert", "diamond",
        "dolphin", "dragon", "drizzle", "drum", "eagle", "echo", "ember", "emerald",
        "engine", "falcon", "feather", "fennel", "fern", "fiddle", "fig", "flint",
        "forest", "fossil", "fountain", "fox", "frost", "galaxy", "garden", "garlic",
        "ginger", "glacier", "globe", "granite", "grape", "grove", "guitar", "hammer",
        "harbor", "hazel", "heather", "heron", "hickory", "hollow", "honey", "hornet",
        "island", "ivory", "jacket", "jaguar", "jasper", "jungle", "juniper", "kettle",
        "kitten", "koala", "ladder", "lagoon", "lantern", "lattice", "lava", "lemon",
        "lilac", "linen", "lobster", "lotus", "lumber", "magnet", "mango", "maple",
        "marble", "meadow", "melon", "meteor", "mint", "mirror", "monsoon", "moss",
        "mountain", "nectar", "needle", "nickel", "nightjar", "nutmeg", "oak", "oasis",
        "obsidian", "octopus", "olive", "onyx", "opossum", "orange", "orbit", "orchid",
        "otter", "oyster", "paddle", "pagoda", "palace", "pancake", "papaya", "parrot",
        "pebble", "pelican", "pepper", "petal", "pewter", "peony", "pillow", "pilot",
        "pine", "pistachio", "planet", "plum", "pocket", "pollen", "pomelo", "poplar",
        "prairie", "prism", "pumpkin", "quarry", "quartz", "quilt", "rabbit", "radish",
        "rainbow", "raven", "ribbon", "river", "robin", "rocket", "rosemary", "saddle",
        "saffron", "sage", "salmon", "sandstone", "sapphire", "satchel", "scarf", "sequoia",
        "shadow", "shell", "silk", "silver", "sketch", "slate", "snowdrop", "socket",
        "sparrow", "spindle", "spruce", "squirrel", "starling", "stone", "summit", "sunset",
        "swallow", "sycamore", "tangerine", "tapestry", "teapot", "temple", "thistle", "thunder",
        "timber", "toffee", "topaz", "tortoise", "tower", "trail", "trumpet", "tulip",
        "tundra", "turtle", "umbrella", "valley", "velvet", "vessel", "vine", "violet",
        "volcano", "walnut", "wander", "willow", "window", "winter", "wizard", "wombat",
        "yarrow", "yellow", "zenith", "zephyr", "zigzag", "zinnia"
    )
}
