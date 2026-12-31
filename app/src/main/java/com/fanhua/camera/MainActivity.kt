package com.fanhua.camera

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.fanhua.camera.ui.FanhuaCameraApp
import com.fanhua.camera.ui.theme.FanhuaTheme
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.material.NexioMaterialLevel
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.GlassMaterialLevel
import com.haooz.softglass.SoftGlassTheme

class MainActivity : AppCompatActivity() {

    private val viewModel: CameraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val controller = viewModel.controller(this)
        setContent {
            // 全局液态玻璃材质档：NexioUI 控件的玻璃参数统一从 NexioMaterial 读取
            NexioMaterial.level = NexioMaterialLevel.Liquid
            SoftGlassTheme(
                level = GlassMaterialLevel.LIQUID,
                isDark = true
            ) {
                NexioTheme(isDark = true) {
                    FanhuaTheme {
                        FanhuaCameraApp(controller)
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return true
            viewModel.onVolumeKey()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
