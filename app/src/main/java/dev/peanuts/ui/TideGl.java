package dev.peanuts.ui;

import android.content.res.Resources;
import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.view.Surface;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import dev.peanuts.app.R;
import static android.opengl.EGL14.*;
import static android.opengl.GLES30.*;

/** Owned by the background's render thread. All GL objects die with its private EGL context. */
final class TideGl {
    private EGLDisplay display = EGL_NO_DISPLAY;
    private EGLContext context = EGL_NO_CONTEXT;
    private EGLSurface surface = EGL_NO_SURFACE;
    private Surface window;
    private int width, height, field, buffer;
    private Program bands, dust, finish;

    private static String read(Resources resources, int id) throws IOException {
        try (InputStream in = resources.openRawResource(id)) {
            return new String(dev.peanuts.app.Streams.readAll(in), StandardCharsets.UTF_8);
        }
    }

    private static final class Program {
        final int id, phase, size;
        Program(Resources res, String common, int vertex, int fragment) throws IOException {
            id = glCreateProgram();
            attach(GL_VERTEX_SHADER, common + read(res, vertex));
            attach(GL_FRAGMENT_SHADER, common + read(res, fragment));
            glLinkProgram(id);
            int[] ok = new int[1];
            glGetProgramiv(id, GL_LINK_STATUS, ok, 0);
            if (ok[0] == 0) throw new IllegalStateException(glGetProgramInfoLog(id));
            phase = glGetUniformLocation(id, "t");
            size = glGetUniformLocation(id, "size");
        }
        private void attach(int kind, String source) {
            int shader = glCreateShader(kind);
            glShaderSource(shader, source);
            glCompileShader(shader);
            int[] ok = new int[1];
            glGetShaderiv(shader, GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) throw new IllegalStateException(glGetShaderInfoLog(shader));
            glAttachShader(id, shader);
            glDeleteShader(shader);
        }
        void use(float t, int w, int h) {
            glUseProgram(id);
            glUniform1f(phase, t);
            glUniform2f(size, w, h);
        }
    }

    void open(Resources resources, SurfaceTexture texture) throws IOException {
        display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        int[] v = new int[2];
        if (!eglInitialize(display, v, 0, v, 1)) throw new IllegalStateException("EGL init");
        int[] attrs = {EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
                EGL_RED_SIZE,8, EGL_GREEN_SIZE,8, EGL_BLUE_SIZE,8, EGL_ALPHA_SIZE,8, EGL_NONE};
        EGLConfig[] config = new EGLConfig[1];
        if (!eglChooseConfig(display,attrs,0,config,0,1,v,0) || v[0] == 0) throw new IllegalStateException("ES 3 config");
        context = eglCreateContext(display,config[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,3,EGL_NONE},0);
        window = new Surface(texture);
        surface = eglCreateWindowSurface(display,config[0],window,new int[]{EGL_NONE},0);
        if (!eglMakeCurrent(display,surface,surface,context)) throw new IllegalStateException("EGL surface");
        String common = read(resources, R.raw.tide_common) + "\n";
        bands = new Program(resources,common,R.raw.tide_band,R.raw.tide_ribbon);
        dust = new Program(resources,common,R.raw.tide_dust,R.raw.tide_point);
        finish = new Program(resources,common,R.raw.tide_screen,R.raw.tide_finish);
        glGenFramebuffers(1,v,0);
        buffer = v[0];
        glGenTextures(1,v,0);
        field = v[0];
        glBlendFunc(GL_ONE,GL_ONE);
    }

    // Accumulate light in linear space, then tone-map once. Cap the intermediate target at 1080p.
    private void resize(int w,int h) {
        float scale = Math.min(1f,1920f / Math.max(w,h));
        width = Math.max(1,Math.round(w*scale));
        height = Math.max(1,Math.round(h*scale));
        glBindTexture(GL_TEXTURE_2D,field);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,width,height,0,GL_RGBA,GL_HALF_FLOAT,null);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,field,0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,width,height,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
                throw new IllegalStateException("Particle buffer unavailable");
        }
    }

    private int viewWidth, viewHeight;
    void draw(float t,int w,int h) {
        glBindFramebuffer(GL_FRAMEBUFFER,buffer);
        if (viewWidth != w || viewHeight != h) {
            resize(w,h);
            viewWidth=w;
            viewHeight=h;
        }
        glViewport(0,0,width,height);
        glClear(GL_COLOR_BUFFER_BIT);
        glEnable(GL_BLEND);
        bands.use(t,width,height);
        glDrawArraysInstanced(GL_TRIANGLE_STRIP,0,514,485);
        dust.use(t,width,height);
        glDrawArrays(GL_POINTS,0,65700);
        glDisable(GL_BLEND);
        glBindFramebuffer(GL_FRAMEBUFFER,0);
        glViewport(0,0,w,h);
        finish.use(t,w,h);
        glBindTexture(GL_TEXTURE_2D,field);
        glDrawArrays(GL_TRIANGLES,0,3);
        if (!eglSwapBuffers(display,surface)) throw new IllegalStateException("EGL swap");
    }

    void close() {
        if (display != EGL_NO_DISPLAY) {
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if (surface != EGL_NO_SURFACE) eglDestroySurface(display,surface);
            if (context != EGL_NO_CONTEXT) eglDestroyContext(display,context);
            eglReleaseThread();
            eglTerminate(display);
        }
        if (window != null) window.release();
    }
}
