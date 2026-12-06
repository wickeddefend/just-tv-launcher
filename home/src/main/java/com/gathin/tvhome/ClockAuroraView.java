package com.gathin.tvhome;

import android.content.Context;
import android.opengl.EGL14;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.opengles.GL10;

/** Low-resolution GLES 2 background. The normal clock UI is composed above it at full resolution. */
final class ClockAuroraView extends GLSurfaceView {
    private static final String TAG = "ClockAurora";
    private static final int FRAME_MS = 42; // up to 24 frames/s
    private static final long LOOP_MS = 144_000;
    private static final String VERTEX =
            "attribute vec2 aPosition; varying mediump vec2 vUv;\n"
            + "void main() { vUv = aPosition * 0.5 + 0.5; gl_Position = vec4(aPosition, 0.0, 1.0); }";
    private static final String CURTAIN_VERTEX =
            "attribute vec2 aPosition; attribute vec3 aLight; varying mediump vec3 vLight;\n"
            + "void main() { vLight = aLight; gl_Position = vec4(aPosition, 0.0, 1.0); }";
    private final Frame renderer;
    private boolean running;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running || !isShown()) return;
            requestRender();
            postDelayed(this, FRAME_MS);
        }
    };

    ClockAuroraView(Context context) {
        super(context);
        setEGLContextClientVersion(2);
        setEGLConfigChooser(ClockAuroraView::chooseAuroraConfig);
        // Keep the fill cost bounded even on 4K TVs; the compositor scales the surface.
        getHolder().setFixedSize(640, 360);
        renderer = new Frame(context.getApplicationContext());
        setRenderer(renderer);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private static EGLConfig chooseAuroraConfig(EGL10 egl, EGLDisplay display) {
        // Multisample only the small aurora surface; some older TV EGL drivers expose no MSAA.
        EGLConfig config = chooseConfig(egl, display, 8, 8, 8, 2);
        if (config == null) config = chooseConfig(egl, display, 8, 8, 8, 0);
        if (config == null) config = chooseConfig(egl, display, 5, 6, 5, 0);
        if (config == null) throw new IllegalArgumentException("No window config for the aurora renderer");
        return config;
    }

    private static EGLConfig chooseConfig(EGL10 egl, EGLDisplay display, int red, int green, int blue,
                                          int samples) {
        int[] attributes = {
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, red,
                EGL14.EGL_GREEN_SIZE, green,
                EGL14.EGL_BLUE_SIZE, blue,
                EGL14.EGL_SAMPLE_BUFFERS, samples > 0 ? 1 : 0,
                EGL14.EGL_SAMPLES, samples,
                EGL14.EGL_NONE
        };
        EGLConfig[] configurations = new EGLConfig[1];
        int[] matching = new int[1];
        if (!egl.eglChooseConfig(display, attributes, configurations, configurations.length, matching)) {
            return null;
        }
        return matching[0] > 0 ? configurations[0] : null;
    }

    void start() {
        if (running) return;
        running = true;
        onResume();
        restartTicker();
    }

    void stop() {
        if (!running) return;
        running = false;
        removeCallbacks(tick);
        onPause();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        // May be invoked during superclass construction, before the renderer exists.
        if (renderer != null && running) restartTicker();
    }

    private void restartTicker() {
        removeCallbacks(tick);
        if (isShown()) post(tick);
    }

    private final class Frame implements Renderer {
        private final FloatBuffer quad = ByteBuffer.allocateDirect(6 * Float.BYTES)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        private final FloatBuffer curtains = ByteBuffer.allocateDirect(
                ClockAuroraMesh.CURTAINS * ClockAuroraMesh.VERTICES *
                ClockAuroraMesh.COMPONENTS * Float.BYTES)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        private final Context context;
        private int curtainProgram;
        private int curtainPosition;
        private int curtainLight;
        private int curtainBase;
        private int curtainCrown;
        private final ClockAuroraMesh mesh = new ClockAuroraMesh(new Random().nextLong());
        private final float[] palette = new float[6];
        private int program;
        private int position;
        private int phase;

        Frame(Context context) {
            this.context = context;
            quad.put(new float[]{-1f, -1f, 3f, -1f, -1f, 3f}).position(0);
        }

        @Override public void onSurfaceCreated(GL10 unused, EGLConfig config) {
            GLES20.glClearColor(0, 0, 0, 1);
            program = 0;
            curtainProgram = 0;
            try {
                program = linkProgram(VERTEX, loadFragment(context, R.raw.clock_aurora));
                position = GLES20.glGetAttribLocation(program, "aPosition");
                phase = GLES20.glGetUniformLocation(program, "uPhase");
                curtainProgram = linkProgram(CURTAIN_VERTEX, loadFragment(context, R.raw.clock_aurora_curtain));
                curtainPosition = GLES20.glGetAttribLocation(curtainProgram, "aPosition");
                curtainLight = GLES20.glGetAttribLocation(curtainProgram, "aLight");
                curtainBase = GLES20.glGetUniformLocation(curtainProgram, "uBase");
                curtainCrown = GLES20.glGetUniformLocation(curtainProgram, "uCrown");
            } catch (IOException | IllegalStateException error) {
                Log.w(TAG, "Aurora unavailable; keeping the black screensaver", error);
                post(() -> {
                    stop();
                    setVisibility(View.GONE);
                });
            }
        }

        @Override public void onSurfaceChanged(GL10 unused, int width, int height) {
            GLES20.glViewport(0, 0, width, height);
        }

        @Override public void onDrawFrame(GL10 unused) {
            if (program == 0) {
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                return;
            }
            GLES20.glUseProgram(program);
            float angle = (float) ((SystemClock.uptimeMillis() % LOOP_MS) * (2.0 * Math.PI / LOOP_MS));
            GLES20.glUniform1f(phase, angle);
            GLES20.glEnableVertexAttribArray(position);
            GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, quad);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3);
            GLES20.glDisableVertexAttribArray(position);
            if (curtainProgram != 0) drawCurtains(angle);
        }
        private void drawCurtains(float angle) {
            mesh.write(curtains, angle);
            mesh.writePalette(palette, angle);
            int stride = ClockAuroraMesh.COMPONENTS * Float.BYTES;
            GLES20.glUseProgram(curtainProgram);
            GLES20.glUniform3fv(curtainBase, 1, palette, 0);
            GLES20.glUniform3fv(curtainCrown, 1, palette, 3);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
            GLES20.glEnableVertexAttribArray(curtainPosition);
            GLES20.glEnableVertexAttribArray(curtainLight);
            curtains.position(0);
            GLES20.glVertexAttribPointer(curtainPosition, 2, GLES20.GL_FLOAT, false, stride, curtains);
            curtains.position(2);
            GLES20.glVertexAttribPointer(curtainLight, 3, GLES20.GL_FLOAT, false, stride, curtains);
            for (int i = 0; i < ClockAuroraMesh.CURTAINS; i++) {
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, i * ClockAuroraMesh.VERTICES,
                        ClockAuroraMesh.VERTICES);
            }
            GLES20.glDisableVertexAttribArray(curtainLight);
            GLES20.glDisableVertexAttribArray(curtainPosition);
            GLES20.glDisable(GLES20.GL_BLEND);
        }
    }

    private static String loadFragment(Context context, int resource) throws IOException {
        try (InputStream input = context.getResources().openRawResource(resource);
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[2048];
            int length;
            while ((length = input.read(chunk)) != -1) buffer.write(chunk, 0, length);
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static int linkProgram(String vertexSource, String fragment) {
        int vertex = compile(GLES20.GL_VERTEX_SHADER, vertexSource);
        int pixel = 0;
        try {
            pixel = compile(GLES20.GL_FRAGMENT_SHADER, fragment);
            int program = GLES20.glCreateProgram();
            GLES20.glAttachShader(program, vertex);
            GLES20.glAttachShader(program, pixel);
            GLES20.glLinkProgram(program);
            int[] status = new int[1];
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0);
            if (status[0] != GLES20.GL_TRUE) {
                String log = GLES20.glGetProgramInfoLog(program);
                GLES20.glDeleteProgram(program);
                throw new IllegalStateException(log);
            }
            return program;
        } finally {
            GLES20.glDeleteShader(vertex);
            if (pixel != 0) GLES20.glDeleteShader(pixel);
        }
    }

    private static int compile(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] status = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] != GLES20.GL_TRUE) {
            String log = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new IllegalStateException(log);
        }
        return shader;
    }
}
