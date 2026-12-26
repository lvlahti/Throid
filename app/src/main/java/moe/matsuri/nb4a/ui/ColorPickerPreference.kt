package moe.matsuri.nb4a.ui

import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.content.res.TypedArrayUtils
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.setPadding
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColorAttr
import io.nekohasekai.sagernet.utils.Theme
import kotlin.math.roundToInt

class ColorPickerPreference
@JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = TypedArrayUtils.getAttr(
        context,
        androidx.preference.R.attr.editTextPreferenceStyle,
        android.R.attr.editTextPreferenceStyle
    )
) : Preference(
    context, attrs, defStyle
) {

    var inited = false

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)

        val widgetFrame = holder.findViewById(android.R.id.widget_frame) as LinearLayout

        if (!inited) {
            inited = true

            val previewColor = context.getColorAttr(R.attr.colorPrimary)
            val surfaceColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorSurface, Color.WHITE
            )
            val preview = getNekoImageViewAtColor(previewColor, 48, 0)
            applySwatchBorder(preview, previewColor, surfaceColor, selected = false)
            widgetFrame.addView(preview)
            widgetFrame.visibility = View.VISIBLE
        }
    }

    private fun applySwatchBorder(
        view: ImageView,
        color: Int,
        surfaceColor: Int,
        selected: Boolean,
    ) {
        val factor = view.resources.displayMetrics.density
        val lowContrast = ColorUtils.calculateContrast(color, surfaceColor) < 1.8
        if (!lowContrast && !selected) return

        val strokeColor = if (selected) {
            context.getColorAttr(R.attr.throneRunningMark)
        } else if (ColorUtils.calculateLuminance(surfaceColor) < 0.5) {
            0x88FFFFFF.toInt()
        } else {
            0x88000000.toInt()
        }
        val ring = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (lowContrast) color else Color.TRANSPARENT)
            if (selected) {
                setStroke((3 * factor).roundToInt(), strokeColor)
            } else {
                setStroke((2 * factor).roundToInt(), strokeColor, 4 * factor, 3 * factor)
            }
        }
        val sizePx = view.layoutParams.width
        val inset = if (selected) (sizePx / 12) else (sizePx / 6)
        view.background = InsetDrawable(ring, inset, inset, inset, inset)
    }

    fun getNekoImageViewAtColor(color: Int, sizeDp: Int, paddingDp: Int): ImageView {
        // dp to pixel
        val factor = context.resources.displayMetrics.density
        val size = (sizeDp * factor).roundToInt()
        val paddingSize = (paddingDp * factor).roundToInt()

        return ImageView(context).apply {
            layoutParams = ViewGroup.LayoutParams(size, size)
            setPadding(paddingSize)
            setImageDrawable(getNekoAtColor(resources, color))
        }
    }

    fun getNekoAtColor(res: Resources, color: Int): Drawable {
        val neko = ResourcesCompat.getDrawable(
            res,
            R.drawable.ic_baseline_fiber_manual_record_24,
            null
        )!!
        DrawableCompat.setTint(neko.mutate(), color)
        return neko
    }

    override fun onClick() {
        super.onClick()

        val factor = context.resources.displayMetrics.density
        val pad = (12 * factor).roundToInt()
        val surfaceColor = MaterialColors.getColor(
            context, com.google.android.material.R.attr.colorSurface, Color.WHITE
        )
        val currentThemeId = getPersistedInt(Theme.THRONE_QDARK).let {
            if (it == 0) Theme.THRONE_QDARK else it
        }
        lateinit var dialog: AlertDialog

        val grid = GridLayout(context).apply {
            columnCount = 4

            val colors = context.resources.getIntArray(R.array.material_colors)
            var i = 0

            for (color in colors) {
                i++ //Theme.kt

                val themeId = i
                val view = getNekoImageViewAtColor(color, 64, 0).apply {
                    applySwatchBorder(this, color, surfaceColor, selected = themeId == currentThemeId)
                    setOnClickListener {
                        persistInt(themeId)
                        dialog.dismiss()
                        callChangeListener(themeId)
                    }
                }
                addView(view)
            }

        }

        val content = ScrollView(context).apply {
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER
                setPadding(pad, pad, pad, pad)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                addView(grid)
            })
        }

        dialog = MaterialAlertDialogBuilder(context).setTitle(title)
            .setView(content)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
