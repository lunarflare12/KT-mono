package dev.dd.carettrail

import com.intellij.openapi.options.ConfigurationException
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.JBUI
import dev.dd.carettrail.config.CaretTrailSettings
import dev.dd.carettrail.config.CaretTrailSettingsStore
import dev.dd.carettrail.config.CaretTrailYaml
import dev.dd.carettrail.math.roundHalfUpToInt
import dev.dd.carettrail.math.toConfigNumber
import dev.dd.carettrail.math.toHexRgb
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import javax.swing.Box
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JSpinner
import javax.swing.SpinnerNumberModel

/**
 * Страница Settings → Appearance & Behavior → Appearance → Cursor Trail.
 * Правит ~/.config/dd-caret-trail/config.yaml и применяет изменения сразу.
 */
class CaretTrailConfigurable : SearchableConfigurable {
    /**
     * Форма живёт только между createComponent() и disposeUIResources().
     * Nullable var здесь — жизненный цикл Swing, не «забыли инициализировать».
     */
    private var form: SettingsForm? = null

    // Java-методы SearchableConfigurable: компилятор 263 не принимает их как override val.
    override fun getId(): String = ID

    override fun getDisplayName(): String = "Cursor Trail"

    override fun createComponent(): JComponent {
        val created = SettingsForm()
        form = created
        created.resetFrom(CaretTrailSettingsStore.reloadNow())
        return created.panel
    }

    override fun isModified(): Boolean {
        val currentForm = form ?: return false
        return currentForm.values() != currentValues()
    }

    override fun apply() {
        val currentForm = form ?: return
        try {
            CaretTrailYaml.upsert(CaretTrailYaml.defaultFile(), currentForm.values())
        } catch (error: Exception) {
            throw ConfigurationException("Could not write ~/.config/dd-caret-trail/config.yaml: " + error.message)
        }
        CaretTrailSettingsStore.reloadNow()
    }

    override fun reset() {
        form?.resetFrom(CaretTrailSettingsStore.reloadNow())
    }

    override fun disposeUIResources() {
        form = null
    }

    private fun currentValues(): Map<String, String> {
        val settings = CaretTrailSettingsStore.current()
        val colorValue = settings.color?.let { "\"${it.toHexRgb()}\"" } ?: "auto"
        return linkedMapOf(
            "enabled" to settings.enabled.toString(),
            "animation_length" to settings.animationLength.toConfigNumber(),
            "short_animation_length" to settings.shortAnimationLength.toConfigNumber(),
            "trail_size" to settings.trailSize.toConfigNumber(),
            "trail_alpha" to settings.trailAlpha.toConfigNumber(),
            "glow_alpha" to settings.glowAlpha.toConfigNumber(),
            "glow_radius" to settings.glowRadius.roundHalfUpToInt().toString(),
            "cursor_width" to settings.cursorWidth.toConfigNumber(),
            "short_move_scale" to settings.shortMoveScale.toConfigNumber(),
            "particles" to settings.particles.toString(),
            "glow" to settings.glow.toString(),
            "blur" to settings.blur.toString(),
            "head" to settings.head.toString(),
            "particle_count" to settings.particleCount.toString(),
            "particle_min_lines" to settings.particleMinLines.toString(),
            "particle_life" to settings.particleLife.toConfigNumber(),
            "color" to colorValue,
        )
    }

    companion object {
        const val ID: String = "dd.caret.trail"
    }
}

/**
 * Поля страницы настроек. Создаётся целиком в конструкторе, без lateinit.
 */
private class SettingsForm {
    val enabled = JBCheckBox("Enable cursor trail")
    val particles = JBCheckBox("Sparks (particle burst on long jumps)")
    val glow = JBCheckBox("Glow / halo around the head")
    val blur = JBCheckBox("Blur (soft edges around the trail)")
    val head = JBCheckBox("Extra head (travelling cursor block)")
    val shortAnimationLength = spinner(0.01, 2.0, 0.01)
    val animationLength = spinner(0.02, 2.0, 0.01)
    val trailSize = spinner(0.0, 1.0, 0.05)
    val trailAlpha = spinner(0.0, 1.0, 0.05)
    val glowAlpha = spinner(0.0, 1.0, 0.05)
    val glowRadius = spinner(0.0, 200.0, 1.0)
    val cursorWidth = spinner(0.1, 3.0, 0.1)
    val shortMoveScale = spinner(0.0, 1.0, 0.05)
    val particleCount = spinner(0.0, 80.0, 1.0)
    val particleMinLines = spinner(1.0, 1000.0, 1.0)
    val particleLife = spinner(0.05, 3.0, 0.01)
    val color = JBTextField(10)
    val panel: JPanel = buildPanel()

    init {
        color.emptyText.text = "auto"
    }

    fun values(): Map<String, String> {
        val colorText = color.text.trim()
        val colorValue =
            when {
                colorText.isEmpty() -> "auto"
                colorText.equals("auto", ignoreCase = true) -> "auto"
                else -> "\"$colorText\""
            }
        return linkedMapOf(
            "enabled" to enabled.isSelected.toString(),
            "animation_length" to animationLength.doubleValue().toConfigNumber(),
            "short_animation_length" to shortAnimationLength.doubleValue().toConfigNumber(),
            "trail_size" to trailSize.doubleValue().toConfigNumber(),
            "trail_alpha" to trailAlpha.doubleValue().toConfigNumber(),
            "glow_alpha" to glowAlpha.doubleValue().toConfigNumber(),
            "glow_radius" to glowRadius.doubleValue().roundHalfUpToInt().toString(),
            "cursor_width" to cursorWidth.doubleValue().toConfigNumber(),
            "short_move_scale" to shortMoveScale.doubleValue().toConfigNumber(),
            "particles" to particles.isSelected.toString(),
            "glow" to glow.isSelected.toString(),
            "blur" to blur.isSelected.toString(),
            "head" to head.isSelected.toString(),
            "particle_count" to particleCount.doubleValue().roundHalfUpToInt().toString(),
            "particle_min_lines" to particleMinLines.doubleValue().roundHalfUpToInt().toString(),
            "particle_life" to particleLife.doubleValue().toConfigNumber(),
            "color" to colorValue,
        )
    }

    fun resetFrom(settings: CaretTrailSettings) {
        enabled.isSelected = settings.enabled
        animationLength.value = settings.animationLength
        shortAnimationLength.value = settings.shortAnimationLength
        glow.isSelected = settings.glow
        blur.isSelected = settings.blur
        head.isSelected = settings.head
        trailSize.value = settings.trailSize
        trailAlpha.value = settings.trailAlpha
        glowAlpha.value = settings.glowAlpha
        glowRadius.value = settings.glowRadius
        cursorWidth.value = settings.cursorWidth
        shortMoveScale.value = settings.shortMoveScale
        particles.isSelected = settings.particles
        particleCount.value = settings.particleCount.toDouble()
        particleMinLines.value = settings.particleMinLines.toDouble()
        particleLife.value = settings.particleLife
        color.text = settings.color?.toHexRgb().orEmpty()
    }

    private fun buildPanel(): JPanel {
        val form = JPanel(GridBagLayout())
        form.border = JBUI.Borders.empty(8, 0, 8, 8)
        val constraints = GridBagConstraints()
        constraints.anchor = GridBagConstraints.WEST
        constraints.insets = JBUI.insets(3, 0, 3, 10)
        var row = 0
        constraints.gridx = 0
        constraints.gridy = row++
        constraints.gridwidth = 3
        form.add(enabled, constraints)
        constraints.gridy = row++
        form.add(JBLabel("Neovide-style trail: the cursor stretched between old and new position. Changes apply immediately."), constraints)
        constraints.gridy = row++
        constraints.insets = JBUI.insets(10, 0, 3, 10)
        form.add(JBLabel("Effects (all off = minimal Neovim look):"), constraints)
        constraints.insets = JBUI.insets(2, 16, 2, 10)
        constraints.gridy = row++
        form.add(particles, constraints)
        constraints.gridy = row++
        form.add(glow, constraints)
        constraints.gridy = row++
        form.add(blur, constraints)
        constraints.gridy = row++
        form.add(head, constraints)
        constraints.insets = JBUI.insets(3, 0, 3, 10)
        constraints.gridy = row++
        constraints.insets = JBUI.insets(10, 0, 3, 10)
        form.add(JBLabel("Motion:"), constraints)
        constraints.insets = JBUI.insets(3, 0, 3, 10)
        row = addLine(form, constraints, row, "Animation length, s:", animationLength, "Neovide cursor_animation_length (0.15)")
        row = addLine(form, constraints, row, "Short-move length, s:", shortAnimationLength, "moves of 1-2 chars while typing (0.04)")
        row = addLine(form, constraints, row, "Trail size (0..1):", trailSize, "how far the tail lags")
        row = addLine(form, constraints, row, "Trail opacity:", trailAlpha, null)
        row = addLine(form, constraints, row, "Glow opacity:", glowAlpha, "used when Glow is on")
        row = addLine(form, constraints, row, "Glow radius, px:", glowRadius, null)
        row = addLine(form, constraints, row, "Cursor width, chars:", cursorWidth, null)
        row = addLine(form, constraints, row, "Short-move opacity:", shortMoveScale, "1.0 = no dimming")
        row = addLine(form, constraints, row, "Spark count:", particleCount, "used when Sparks is on")
        row = addLine(form, constraints, row, "Min jump, lines:", particleMinLines, null)
        row = addLine(form, constraints, row, "Spark life, s:", particleLife, null)
        row = addLine(form, constraints, row, "Colour:", color, "auto = theme caret colour, or #rrggbb")
        constraints.gridx = 0
        constraints.gridy = row
        constraints.gridwidth = 3
        constraints.weighty = 1.0
        constraints.fill = GridBagConstraints.BOTH
        form.add(Box.createVerticalGlue(), constraints)
        return form
    }
}

private fun spinner(
    low: Double,
    high: Double,
    step: Double,
): JSpinner {
    val spinner = JSpinner(SpinnerNumberModel(low, low, high, step))
    val editor = spinner.editor
    if (editor is JSpinner.DefaultEditor) {
        editor.textField.columns = 6
    }
    return spinner
}

private fun addLine(
    form: JPanel,
    constraints: GridBagConstraints,
    row: Int,
    title: String,
    field: JComponent,
    hint: String?,
): Int {
    constraints.gridy = row
    constraints.gridwidth = 1
    constraints.weighty = 0.0
    constraints.fill = GridBagConstraints.NONE
    constraints.gridx = 0
    constraints.weightx = 0.0
    form.add(JBLabel(title), constraints)
    constraints.gridx = 1
    form.add(field, constraints)
    constraints.gridx = 2
    constraints.weightx = 1.0
    val hintLabel = JBLabel(hint.orEmpty())
    hintLabel.foreground = JBUI.CurrentTheme.ContextHelp.FOREGROUND
    form.add(hintLabel, constraints)
    return row + 1
}

private fun JSpinner.doubleValue(): Double = (value as Number).toDouble()
