package com.example.appdeprueba;
import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.AttributeSet;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import android.media.MediaRecorder;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {
    private ImageButton boton1;
    private boolean isToggleOn = false;
    private TextView statusTextView;
    private boolean isRecording = false;
    private String outputFile;
    private AudioRecord audioRecord;
    private Thread recordingThread;
    private Thread visualizerThread;
    private int bufferSize;
    private final int sampleRate = 44100; // Calidad CD
    private final int channelConfig = AudioFormat.CHANNEL_IN_MONO;
    private final int audioFormat = AudioFormat.ENCODING_PCM_16BIT;
    private AudioVisualizerView audioVisualizerView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

       boton1 = findViewById(R.id.boton1);
       statusTextView = findViewById(R.id.statusTextView);
       audioVisualizerView = findViewById(R.id.audioVisualizerView);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_MEDIA_AUDIO},
                    1);
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_EXTERNAL_STORAGE},
                    1);
        }
        boton1.setOnClickListener(new View.OnClickListener() {
           @Override
           public void onClick(View v) {
               isToggleOn = !isToggleOn;
               if (isToggleOn) {
                   boton1.setBackgroundTintList(ContextCompat.getColorStateList(MainActivity.this, R.color.verde));
                   //Toast.makeText(MainActivity.this, "Encendido", Toast.LENGTH_SHORT).show();
                   startRecording(); // Primero configura AudioRecord y comienza a grabar
                   //startAudioRecordingWithVisualizer(); // Luego, usa esa misma instancia para el visualizador
                   statusTextView.setText("Encendido");

               } else {
                   boton1.setBackgroundTintList(ContextCompat.getColorStateList(MainActivity.this, R.color.rojo));
                   //Toast.makeText(MainActivity.this, "Apagado", Toast.LENGTH_SHORT).show();
                   stopRecording();
                   //stopAudioRecordingWithVisualizer();
                    statusTextView.setText("Apagado");
               }
               // Mostrar un Toast con el estado actual
               //Toast.makeText(MainActivity.this, "Estado: " + (isToggleOn ? "Encendido" : "Apagado"), Toast.LENGTH_SHORT).show();
           }

       });

        Button btnLiveAudio = findViewById(R.id.btnLiveAudio);
        btnLiveAudio.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, LiveAudioActivity.class);
            startActivity(intent);
        });
    }
        private void startRecording() {
        bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat);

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

        audioRecord.startRecording();
        isRecording = true;

        // Archivo de salida (en carpeta segura)
        String fileName = "grabacion_" + System.currentTimeMillis() + ".wav";
        outputFile = String.valueOf(new File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), fileName));

        // Iniciar hilo de grabación
        recordingThread = new Thread(() -> writeAudioDataToFile(), "AudioRecorder Thread");
        recordingThread.start();

        Toast.makeText(this, "Grabando (Audio)...", Toast.LENGTH_SHORT).show();
    }
    private void writeAudioDataToFile() {
        byte[] audioData = new byte[bufferSize];

        try (FileOutputStream fos = new FileOutputStream(outputFile)) {

            // Escribimos un encabezado WAV falso (lo corregiremos al final)
            writeWavHeader(fos, sampleRate, channelConfig, audioFormat);

            while (isRecording) {
                int read = audioRecord.read(audioData, 0, audioData.length);
                if (read > 0) {
                    fos.write(audioData, 0, read);
                }
            }

            // Al finalizar, reescribimos el encabezado WAV real
            updateWavHeader(new File(outputFile));

        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    private void stopRecording() {
        if (audioRecord != null) {
            isRecording = false;
            audioRecord.stop();
            audioRecord.release();
            audioRecord = null;
            recordingThread = null;

            Toast.makeText(this, "Grabación finalizada", Toast.LENGTH_SHORT).show();

            // Registrar en MediaStore
            exportWavToPublicStorage(new File(outputFile));
        }
    }
    private void writeWavHeader(FileOutputStream out, int sampleRate, int channels, int encoding) throws IOException {
        short numChannels = (channels == AudioFormat.CHANNEL_IN_MONO) ? (short) 1 : (short) 2;
        short bitDepth = (encoding == AudioFormat.ENCODING_PCM_16BIT) ? (short) 16 : (short) 8;

        byte[] header = new byte[44];

        long byteRate = sampleRate * numChannels * bitDepth / 8;

        // ChunkID
        header[0] = 'R'; header[1] = 'I'; header[2] = 'F'; header[3] = 'F';
        // ChunkSize (placeholder)
        header[4] = header[5] = header[6] = header[7] = 0;
        // Format
        header[8] = 'W'; header[9] = 'A'; header[10] = 'V'; header[11] = 'E';
        // Subchunk1 ID
        header[12] = 'f'; header[13] = 'm'; header[14] = 't'; header[15] = ' ';
        // Subchunk1 size (16 for PCM)
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0;
        // Audio format (1 = PCM)
        header[20] = 1; header[21] = 0;
        // Num channels
        header[22] = (byte) numChannels; header[23] = 0;
        // Sample rate
        header[24] = (byte)(sampleRate & 0xff);
        header[25] = (byte)((sampleRate >> 8) & 0xff);
        header[26] = (byte)((sampleRate >> 16) & 0xff);
        header[27] = (byte)((sampleRate >> 24) & 0xff);
        // Byte rate
        header[28] = (byte)(byteRate & 0xff);
        header[29] = (byte)((byteRate >> 8) & 0xff);
        header[30] = (byte)((byteRate >> 16) & 0xff);
        header[31] = (byte)((byteRate >> 24) & 0xff);
        // Block align
        short blockAlign = (short) (numChannels * bitDepth / 8);
        header[32] = (byte)(blockAlign & 0xff); header[33] = (byte)((blockAlign >> 8) & 0xff);
        // Bits per sample
        header[34] = (byte) bitDepth; header[35] = 0;
        // Subchunk2 ID
        header[36] = 'd'; header[37] = 'a'; header[38] = 't'; header[39] = 'a';
        // Subchunk2 size (placeholder)
        header[40] = header[41] = header[42] = header[43] = 0;

        out.write(header, 0, 44);
    }
    private void updateWavHeader(File wavFile) throws IOException {
        RandomAccessFile raf = new RandomAccessFile(wavFile, "rw");

        long fileLength = raf.length();
        long dataSize = fileLength - 44;

        raf.seek(4);
        raf.writeInt((int)(fileLength - 8)); // ChunkSize

        raf.seek(40);
        raf.writeInt((int)dataSize); // Subchunk2Size

        raf.close();
    }
    private void exportWavToPublicStorage(File sourceFile) {
        if (!sourceFile.exists()) {
            Toast.makeText(this, "Archivo no encontrado", Toast.LENGTH_SHORT).show();
            return;
        }

        String fileName = sourceFile.getName();

        ContentValues values = new ContentValues();
        values.put(MediaStore.Audio.Media.DISPLAY_NAME, fileName);
        values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav");
        values.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC);

        ContentResolver resolver = getContentResolver();
        Uri collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri audioUri = resolver.insert(collection, values);

        if (audioUri == null) {
            Toast.makeText(this, "No se pudo registrar en MediaStore", Toast.LENGTH_SHORT).show();
            return;
        }

        try (
                InputStream in = new FileInputStream(sourceFile);
                OutputStream out = resolver.openOutputStream(audioUri)
        ) {
            if (out == null) {
                Toast.makeText(this, "Error al abrir el destino", Toast.LENGTH_SHORT).show();
                return;
            }

            byte[] buffer = new byte[4096];
            int bytesRead;

            while ((bytesRead = in.read(buffer)) != -1) {
                out.write(buffer, 0, bytesRead);
            }

            Toast.makeText(this, "Guardado en Music/" + fileName, Toast.LENGTH_LONG).show();

        } catch (IOException e) {
            Toast.makeText(this, "Error al copiar archivo: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
    private void startAudioRecordingWithVisualizer() {

        // Sale del bucle si es interrumpido
         visualizerThread = new Thread(() -> {
            byte[] buffer = new byte[bufferSize];

            while (isRecording && audioRecord != null) {
                int read = audioRecord.read(buffer, 0, buffer.length);
                if (read > 0) {
                    int sum = 0;
                    for (int i = 0; i < read; i += 2) {
                        int value = (buffer[i] & 0xFF) | (buffer[i + 1] << 8);
                        sum += Math.abs(value);
                    }
                    int amplitude = sum / (read / 2);

                    runOnUiThread(() -> {
                        if (audioVisualizerView != null) {
                            audioVisualizerView.updateVisualizer(amplitude);
                        }
                    });
                }

                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    break; // Sale del bucle si es interrumpido
                }
            }
        });

        visualizerThread.start(); // <- inicia el hilo
    }
    private void stopAudioRecordingWithVisualizer() {
        if (audioRecord != null) {
            isRecording = false;
            audioRecord.stop();
            audioRecord.release();
            audioRecord = null;
        }
    }
    public static class AudioVisualizerView extends View {

        private Paint paint;
        private int amplitude = 0;

        public AudioVisualizerView(Context context, AttributeSet attrs) {
            super(context, attrs);
            paint = new Paint();
            paint.setColor(Color.GREEN); // Puedes cambiar el color aquí
            paint.setStrokeWidth(6f);
        }

        public void updateVisualizer(int amplitude) {
            this.amplitude = Math.abs(amplitude);
            invalidate(); // Llama a onDraw()
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int height = getHeight();
            int width = getWidth();
            int middle = height / 2;

            // Escalar la amplitud al tamaño de la pantalla
            int scaledHeight = (amplitude * height) / 32768;

            canvas.drawRect(0, middle - scaledHeight / 2, width, middle + scaledHeight / 2, paint);

        }
    }
}