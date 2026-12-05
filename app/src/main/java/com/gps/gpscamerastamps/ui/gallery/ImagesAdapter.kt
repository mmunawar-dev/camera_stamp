package com.gps.gpscamerastamps.ui.gallery

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Size
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.gps.gpscamerastamps.R
import com.gps.gpscamerastamps.databinding.ItemImageBinding
import com.gps.gpscamerastamps.util.BitmapUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Grid adapter for gallery images. Thumbnails are requested at grid-cell size
 * through the ContentResolver (or a sampled decode below Q) so multi-megapixel
 * photos never get decoded at full resolution into the RecyclerView.
 */
class ImagesAdapter(
    private val onClick: (GalleryViewModel.GalleryImage) -> Unit
) : RecyclerView.Adapter<ImagesAdapter.ImageHolder>() {

    private var items: List<GalleryViewModel.GalleryImage> = emptyList()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun submit(newItems: List<GalleryViewModel.GalleryImage>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ImageHolder {
        val binding = ItemImageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ImageHolder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: ImageHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        scope.cancel()
    }

    inner class ImageHolder(private val binding: ItemImageBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(image: GalleryViewModel.GalleryImage) {
            binding.imageThumb.scaleType = ImageView.ScaleType.CENTER_CROP
            binding.imageThumb.setImageResource(R.drawable.ic_image)
            binding.imageThumb.tag = image.uri
            binding.stampBadge.setBackgroundResource(R.drawable.bg_icon_box)

            val target = binding.imageThumb
            val appContext = target.context.applicationContext
            scope.launch {
                val thumb = loadThumbnail(appContext, image.uri, 320)
                if (target.tag == image.uri && thumb != null) {
                    target.setImageBitmap(thumb)
                }
            }
            binding.root.setOnClickListener { onClick(image) }
        }
    }

    private suspend fun loadThumbnail(
        context: android.content.Context,
        uri: Uri,
        sizePx: Int
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
            } else {
                BitmapUtils.decodeSampled(context, uri, sizePx)
            }
        }.getOrNull()
    }
}
