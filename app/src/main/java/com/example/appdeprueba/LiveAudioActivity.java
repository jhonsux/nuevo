package com.example.appdeprueba;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

public class LiveAudioActivity extends AppCompatActivity {

    private AudioRecord audioRecord;
    private AudioTrack audioTrack;
    private boolean isMonitoring = false;
    private Thread monitoringThread;
    private final int sampleRate = 44100;
    private final int audioFormat = AudioFormat.ENCODING_PCM_16BIT;
    private final int channelConfig = AudioFormat.CHANNEL_IN_MONO;

    private Button btnIniciarMonitoreo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live_audio);

        btnIniciarMonitoreo = findViewById(R.id.btnIniciarMonitoreo);

        btnIniciarMonitoreo.setOnClickListener(v -> {
            if (!isMonitoring) {
                startLiveMonitoring();
                btnIniciarMonitoreo.setText("Detener");
            } else {
                stopLiveMonitoring();
                btnIniciarMonitoreo.setText("Iniciar");
            }
        });
    }

    private void startLiveMonitoring() {
        int bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat);

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            // TODO: Consider calling
            //    ActivityCompat#requestPermissions
            // here to request the missing permissions, and then overriding
            //   public void onRequestPermissionsResult(int requestCode, String[] permissions,
            //                                          int[] grantResults)
            // to handle the case where the user grants the permission. See the documentation
            // for ActivityCompat#requestPermissions for more details.
            return;
        }
        audioRecord = new AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                bufferSize
        );

        audioTrack = new AudioTrack(
                AudioManager.STREAM_MUSIC,
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                audioFormat,
                bufferSize,
                AudioTrack.MODE_STREAM
        );

        AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);
        audioManager.setSpeakerphoneOn(true); // Forzar altavoz

        audioRecord.startRecording();
        audioTrack.play();
        isMonitoring = true;

        monitoringThread = new Thread(() -> {
            byte[] buffer = new byte[bufferSize];
            while (isMonitoring) {
                int read = audioRecord.read(buffer, 0, buffer.length);
                if (read > 0) {
                    audioTrack.write(buffer, 0, read);
                }
            }
        }, "LiveMonitoringThread");

        monitoringThread.start();

        Toast.makeText(this, "Monitoreo iniciado", Toast.LENGTH_SHORT).show();
    }

    private void stopLiveMonitoring() {
        isMonitoring = false;

        if (audioRecord != null) {
            audioRecord.stop();
            audioRecord.release();
            audioRecord = null;
        }

        if (audioTrack != null) {
            audioTrack.stop();
            audioTrack.release();
            audioTrack = null;
        }

        if (monitoringThread != null) {
            monitoringThread = null;
        }

        Toast.makeText(this, "Monitoreo detenido", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopLiveMonitoring();
    }
}
