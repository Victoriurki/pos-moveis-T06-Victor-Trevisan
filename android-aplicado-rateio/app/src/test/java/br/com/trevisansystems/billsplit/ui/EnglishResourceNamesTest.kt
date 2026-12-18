package br.com.trevisansystems.billsplit.ui

import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** SDD english-resource-names: EN-01, EN-02 */
@RunWith(RobolectricTestRunner::class)
class EnglishResourceNamesTest {

    private val colors = linkedMapOf(
        "cream_background" to 0xFFEFE6D2.toInt(), "ink" to 0xFF111111.toInt(), "ochre_action" to 0xFFE0A93B.toInt(),
        "ochre_pressed" to 0xFFC8912A.toInt(), "slate" to 0xFF3D5A73.toInt(), "terracotta" to 0xFFA44A2A.toInt(),
        "field_white" to 0xFFFFFFFF.toInt(), "cream_disabled" to 0xFFE2D8C2.toInt(), "warm_gray" to 0xFF5C554C.toInt(),
        "transparent" to 0x00000000,
    )
    private val portugueseColors = listOf(
        "creme_fundo", "tinta", "ocre_acao", "ocre_pressionado", "ardosia", "terracota", "branco_campo",
        "creme_desabilitado", "cinza_quente", "transparente",
    )
    private val badges = listOf("bg_badge_slate", "bg_badge_ochre_action", "bg_badge_terracotta", "bg_badge_ink")
    private val portugueseBadges = listOf("bg_badge_ardosia", "bg_badge_ocre_acao", "bg_badge_terracota", "bg_badge_tinta")

    private fun fields(type: Class<*>) = type.fields.map { it.name }.toSet()

    @Test
    fun `EN-01 colors and badges are named in English only`() {
        val colorNames = fields(R.color::class.java)
        val drawableNames = fields(R.drawable::class.java)

        assertTrue("missing ${colors.keys - colorNames}", colorNames.containsAll(colors.keys))
        assertTrue("left in Portuguese ${portugueseColors.filter { it in colorNames }}", portugueseColors.none { it in colorNames })
        assertTrue("missing ${badges - drawableNames}", drawableNames.containsAll(badges))
        assertTrue("left in Portuguese ${portugueseBadges.filter { it in drawableNames }}", portugueseBadges.none { it in drawableNames })
    }

    @Test
    fun `EN-02 the renamed colors keep their values`() {
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        colors.forEach { (name, value) ->
            val id = R.color::class.java.getField(name).getInt(null)
            assertEquals(name, value, ContextCompat.getColor(app, id))
        }
    }
}
