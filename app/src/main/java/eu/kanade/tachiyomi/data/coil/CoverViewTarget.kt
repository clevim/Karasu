package eu.kanade.tachiyomi.data.coil

import android.view.View
import android.widget.ImageView
import androidx.core.view.isVisible
import androidx.vectordrawable.graphics.drawable.VectorDrawableCompat
import coil3.Image
import coil3.target.ImageViewTarget
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.InkCoverPlaceholder
import eu.kanade.tachiyomi.util.view.isInkStyle
import android.R as AR

class CoverViewTarget(
    view: ImageView,
    val progress: View? = null,
    val scaleType: ImageView.ScaleType = ImageView.ScaleType.CENTER_CROP,
) : ImageViewTarget(view) {

    override fun onError(error: Image?) {
        //val drawable = error?.asDrawable(view.context.resources)

        progress?.isVisible = false
        if (view.context.isInkStyle()) {
            view.scaleType = scaleType
            view.setImageDrawable(null)
            InkCoverPlaceholder.set(view, true)
            return
        }
        view.scaleType = ImageView.ScaleType.CENTER
        val vector = VectorDrawableCompat.create(
            view.context.resources,
            R.drawable.ic_broken_image_24dp,
            null,
        )
        vector?.setTint(view.context.getResourceColor(AR.attr.textColorSecondary))
        view.setImageDrawable(vector)
    }

    override fun onStart(placeholder: Image?) {
        //val drawable = placeholder?.asDrawable(view.context.resources)

        progress?.isVisible = true
        InkCoverPlaceholder.set(view, false)
        view.scaleType = scaleType
        super.onStart(placeholder)
    }

    override fun onSuccess(result: Image) {
        //val drawable = result?.asDrawable(view.context.resources)

        progress?.isVisible = false
        InkCoverPlaceholder.set(view, false)
        view.scaleType = scaleType
        super.onSuccess(result)
    }
}
