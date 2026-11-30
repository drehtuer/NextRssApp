package de.drehtuer.nextrss.ui.entry

import android.content.Context
import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.asImage
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import kotlinx.coroutines.awaitCancellation

/** An image loader without network: URLs containing "fail" fail, "slow" never finish, all others succeed. */
fun testImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(
            Interceptor { chain ->
                val url = chain.request.data.toString()
                when {
                    "fail" in url -> ErrorResult(image = null, request = chain.request, throwable = java.io.IOException("offline"))
                    "slow" in url -> awaitCancellation()
                    else -> SuccessResult(image = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).asImage(), request = chain.request)
                }
            },
        )
    }
    .build()
