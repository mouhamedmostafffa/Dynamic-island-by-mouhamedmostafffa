package com.example.dynamicisland.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dynamicisland.core.IslandBus
import com.example.dynamicisland.core.Note
import com.example.dynamicisland.core.Store
import kotlinx.coroutines.delay
import java.io.File

/** تسجيل صوتي: بيبدأ فورًا ويحفظ في الملاحظات. (شغّال في المقدمة عشان أندرويد يسمح بالمايك.) */
class RecordActivity : ComponentActivity() {
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "اسمح بإذن الميكروفون من التطبيق الأول", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        try {
            val f = File(filesDir, "voice_${System.currentTimeMillis()}.m4a")
            val r = MediaRecorder(this)
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            IslandBus.selfRecording = true
            rec = r
            file = f
            startedAt = System.currentTimeMillis()
        } catch (_: Exception) {
            rec = null
            Toast.makeText(this, "تعذّر بدء التسجيل", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface {
                    val el = remember { mutableLongStateOf(0L) }
                    LaunchedEffect(Unit) {
                        while (true) {
                            el.longValue = System.currentTimeMillis() - startedAt
                            delay(500)
                        }
                    }
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("🎙 جاري التسجيل  " + fmt(el.longValue), fontSize = 18.sp)
                        Button(onClick = {
                            stopAndSave()
                            finish()
                        }) { Text("إيقاف وحفظ") }
                    }
                }
            }
        }
    }

    private fun stopAndSave() {
        rec?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        rec = null
        IslandBus.selfRecording = false
        file?.let {
            if (it.exists() && it.length() > 0) Store.addNote(Note(System.currentTimeMillis(), "", it.absolutePath))
        }
        file = null
    }

    override fun onDestroy() {
        stopAndSave()
        super.onDestroy()
    }
}
