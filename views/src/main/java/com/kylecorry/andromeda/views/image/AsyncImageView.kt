package com.kylecorry.andromeda.views.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.kylecorry.luna.concurrency.CoroutineQueueRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AsyncImageView(context: Context, attrs: AttributeSet?) : AppCompatImageView(context, attrs),
    LifecycleEventObserver {

    private var imageLoader = CoroutineQueueRunner()
    private var loadJob: Job? = null
    private var lastBitmap: Bitmap? = null
    private var loadOwner: LifecycleOwner? = null

    var clearOnPause = false

    fun setImageBitmap(
        lifecycleOwner: LifecycleOwner,
        provider: suspend () -> Bitmap
    ) {
        cancelLoad()
        loadOwner = lifecycleOwner
        lifecycleOwner.lifecycle.addObserver(this)

        loadJob = lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                imageLoader.replace {
                    withContext(Dispatchers.Main) {
                        super.setImageDrawable(null)
                    }
                    lastBitmap = withContext(Dispatchers.IO) {
                        lastBitmap?.recycle()
                        provider.invoke()
                    }
                    withContext(Dispatchers.Main) {
                        if (lastBitmap?.isRecycled == false) {
                            // WHY: super.setImageBitmap calls setImageDrawable, which would cancel this load
                            super.setImageDrawable(lastBitmap?.toDrawable(resources))
                        }
                    }
                }
            }
        }
    }

    fun recycleLastBitmap(clearView: Boolean = true) {
        if (clearView) {
            imageLoader.cancel()
            // WHY: The image should still load the next time the lifecycle is resumed
            super.setImageDrawable(null)
        }
        lastBitmap?.recycle()
        lastBitmap = null
    }

    override fun setImageBitmap(bm: Bitmap?) {
        cancelLoad()
        super.setImageBitmap(bm)
    }

    override fun setImageDrawable(drawable: Drawable?) {
        cancelLoad()
        super.setImageDrawable(drawable)
    }

    override fun setImageResource(resId: Int) {
        cancelLoad()
        super.setImageResource(resId)
    }

    override fun setImageURI(uri: Uri?) {
        cancelLoad()
        super.setImageURI(uri)
    }

    override fun setImageIcon(icon: Icon?) {
        cancelLoad()
        super.setImageIcon(icon)
    }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        if (event == Lifecycle.Event.ON_DESTROY || (clearOnPause && event == Lifecycle.Event.ON_PAUSE)) {
            recycleLastBitmap(true)
        }
    }

    private fun cancelLoad() {
        loadOwner?.lifecycle?.removeObserver(this)
        loadOwner = null
        loadJob?.cancel()
        imageLoader.cancel()
    }

}
