package com.fanhua.camera

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.fanhua.camera.camera.core.CameraController
import com.fanhua.camera.camera.core.CameraXEngine
import com.fanhua.camera.camera.core.CaptureMode

/**
 * 相机引擎的生命周期宿主。
 *
 * 引擎（CameraX 绑定、GL 管线、录制会话）比 Activity 活得更久：
 * 交给 ViewModel 持有，配置变化不会重建相机；Activity 销毁时由 [onCleared] 统一释放。
 */
class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private var engine: CameraXEngine? = null

    fun controller(lifecycleOwner: LifecycleOwner): CameraController {
        return engine ?: CameraXEngine(getApplication(), lifecycleOwner, viewModelScope)
            .also { engine = it }
    }

    /** 音量键快门：照片 / 超分模式拍照，视频 / 专业模式开始或停止录像。 */
    fun onVolumeKey() {
        val controller = engine ?: return
        val snapshot = controller.state.value
        when (snapshot.mode) {
            CaptureMode.PHOTO, CaptureMode.SUPER_RES -> controller.takePhoto()
            CaptureMode.VIDEO, CaptureMode.PRO ->
                if (snapshot.recording) controller.stopRecording() else controller.startRecording()
        }
    }

    override fun onCleared() {
        engine?.release()
        engine = null
        super.onCleared()
    }
}
