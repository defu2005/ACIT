package org.acit.cameratest

import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.camera.view.PreviewView
import java.util.concurrent.CompletableFuture

class CameraTestActivity : ComponentActivity() {
    val previewSurface = CompletableFuture<SurfaceHolder>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getStringExtra("camera_api") == "camerax") {
            setContentView(PreviewView(this).apply {
                id = R.id.camera_preview
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            })
            return
        }
        val preview = SurfaceView(this)
        preview.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                previewSurface.complete(holder)
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                previewSurface.cancel(false)
            }
        })
        setContentView(preview)
    }
}
