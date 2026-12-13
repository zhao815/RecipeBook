package com.zhao815.recipebook.ui

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.util.AttributeSet
import android.view.Surface
import android.view.TextureView
import java.io.File

/**
 * 就地播放的视频：铺满卡片宽度，按视频真实比例定高，不裁切、不压缩。
 * 直接继承 TextureView，自己按真实宽高比测量高度——不包一层 FrameLayout，
 * 避免自定义 onMeasure 截断父容器对子视图的测量。
 */
class InlineVideoPlayer @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : TextureView(context, attrs) {

    private var player: MediaPlayer? = null
    private var videoW = 0
    private var videoH = 0
    private var pending: File? = null

    init {
        surfaceTextureListener = object : SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                pending?.let { open(it, Surface(st)) }
            }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                releasePlayer()
                return true
            }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
    }

    private fun open(file: File, surface: Surface) {
        releasePlayer()
        try {
            val mp = MediaPlayer().apply {
                // 用 Uri 设置数据源：和能正常播放的系统播放器同一条路径，避开中文路径字符串问题。
                setDataSource(context, Uri.fromFile(file))
                setSurface(surface)
                setOnPreparedListener { p ->
                    videoW = p.videoWidth
                    videoH = p.videoHeight
                    requestLayout()
                    // 渲染一帧当封面，停住等点播放
                    p.start()
                    p.seekTo(1)
                    p.pause()
                    // 封面就绪 = 没在播，显示播放按钮
                    onState?.invoke(false)
                }
                setOnErrorListener { _, _, _ -> onState?.invoke(false); true }
                prepareAsync()
            }
            player = mp
        } catch (e: Exception) {
            onState?.invoke(false)
        }
    }

    var onState: ((playing: Boolean) -> Unit)? = null

    fun setVideo(file: File) {
        pending = file
        surfaceTexture?.let { open(file, Surface(it)) }
    }

    fun togglePlay() {
        player?.let { p ->
            if (p.isPlaying) {
                p.pause()
                onState?.invoke(false)
            } else {
                p.start()
                onState?.invoke(true)
            }
        }
    }

    fun pause() { player?.let { if (it.isPlaying) it.pause() } }

    private fun releasePlayer() {
        player?.let { p ->
            try { if (p.isPlaying) p.stop() } catch (e: Exception) {}
            try { p.release() } catch (e: Exception) {}
        }
        player = null
    }

    fun release() = releasePlayer()

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        val height = if (videoW > 0 && videoH > 0) {
            (width.toFloat() * videoH / videoW).toInt()
        } else {
            width * 9 / 16
        }
        setMeasuredDimension(width, height)
    }
}
