package karasu.presentation.wrapped

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.tan

/*
 * The year in review's booster pack in 3D, drawn like a manga panel rather than lit like a photo:
 * the mesh Tripo made from the app's icon (decoded once from its GLB into a plain vertex file, so
 * no 3D engine ships with the app), shaded in three flat light bands with no gradient, an ink
 * outline from an inverted hull, a hard-edged highlight and a flat sheen stripe that slides as the
 * pack turns. It is a few hundred lines of OpenGL ES 2 on a TextureView, so it blends with Compose.
 */

private const val MESH = "booster/booster.kbm"
private const val TEXTURE = "booster/booster.jpg"

/** Vertical field of view, and how much of the view's height the pack fills when it faces you. */
private const val FOV = 30f
private const val FILL = 0.85f

/** The ink outline's width, in dp. */
private const val INK_WIDTH = 2.2f

/** Where the three light bands start (the light's cosine) and how bright each band is. */
private const val BAND_LIT = 0.42f
private const val BAND_MID = 0.0f

/** Whether the app ships the 3D pack (the 2D one is drawn when it does not, or fails). */
internal fun hasBoosterModel(context: Context): Boolean =
    runCatching { context.assets.open(MESH).close(); true }.getOrDefault(false)

/** A 3D pack on screen: whether it shows yet, where it sits and a picture of it for the tear. */
@Stable
internal class BoosterModelState {
    /** True once the first frame is on screen, so the 2D stand-in can go. */
    var ready by mutableStateOf(false)
        internal set

    /** True if the device can't draw it: the 2D pack stays. */
    var failed by mutableStateOf(false)
        internal set

    /** The pack's box when it faces you, as fractions of the view (for the tear line). */
    var packBounds by mutableStateOf(Rect(0f, 0f, 1f, 1f))
        internal set

    internal var view: TextureView? = null

    /** The pack as it looks right now, to tear in two. */
    fun snapshot(): ImageBitmap? = view?.takeIf { it.isAvailable }?.bitmap?.asImageBitmap()
}

/**
 * The 3D pack. [turn] spins it around its height in degrees, [tilt] tips it towards or away from
 * you, and [sheen] slides the flat highlight stripe across its face (about -0.4 to 1).
 */
@Composable
internal fun BoosterModel(state: BoosterModelState, turn: Float, tilt: Float, sheen: Float, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context ->
            TextureView(context).apply {
                isOpaque = false
                val renderer = PackRenderer(context.applicationContext, state, resources.displayMetrics.density)
                surfaceTextureListener = renderer
                tag = renderer
                state.view = this
            }
        },
        update = { (it.tag as PackRenderer).pose(turn, tilt, sheen) },
        onRelease = {
            (it.tag as? PackRenderer)?.stop()
            if (state.view === it) state.view = null
        },
        modifier = modifier,
    )
}

/** Draws the pack on its own thread into a TextureView's surface, about 60 times a second. */
private class PackRenderer(
    private val context: Context,
    private val state: BoosterModelState,
    private val density: Float,
) : TextureView.SurfaceTextureListener {

    private val main = Handler(Looper.getMainLooper())

    @Volatile private var turn = 0f

    @Volatile private var tilt = 0f

    @Volatile private var sheen = 0.3f

    @Volatile private var width = 0

    @Volatile private var height = 0

    /** The running draw loop's switch: each surface gets its own, so an old loop never draws on. */
    private var alive: AtomicBoolean? = null

    fun pose(turn: Float, tilt: Float, sheen: Float) {
        this.turn = turn
        this.tilt = tilt
        this.sheen = sheen
    }

    /**
     * Stops drawing without waiting: the loop lets go of EGL and the surface on its own thread,
     * so tearing the pack open never holds up the frame the cards come out on.
     */
    fun stop() {
        alive?.set(false)
        alive = null
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        this.width = width
        this.height = height
        stop()
        val switch = AtomicBoolean(true)
        alive = switch
        Thread({ run(surface, switch) }, "BoosterPack").start()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        this.width = width
        this.height = height
    }

    // The draw loop releases the surface once it has let go of it (hence false).
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        stop()
        return false
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private fun fail() {
        main.post { state.failed = true }
    }

    private fun run(surface: SurfaceTexture, alive: AtomicBoolean) {
        val egl = Egl()
        try {
            if (!egl.start(surface)) {
                fail()
                return
            }
            val scene = Scene(context)
            var shown = false
            while (alive.get()) {
                val started = SystemClock.uptimeMillis()
                scene.draw(width, height, turn, tilt, sheen, density)
                if (!egl.swap()) break
                if (!shown) {
                    shown = true
                    val bounds = scene.bounds(width, height)
                    main.post {
                        state.packBounds = bounds
                        state.ready = true
                    }
                }
                val rest = FRAME_MS - (SystemClock.uptimeMillis() - started)
                if (rest > 0) Thread.sleep(rest)
            }
            scene.release()
        } catch (e: Throwable) {
            if (alive.get()) fail()
        } finally {
            egl.release()
            surface.release()
        }
    }

    private companion object {
        const val FRAME_MS = 16L
    }
}

/** The EGL plumbing: a GLES 2 context with alpha (so the story shows through) and 4× MSAA if it can. */
private class Egl {
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var surface: EGLSurface = EGL14.EGL_NO_SURFACE

    fun start(window: SurfaceTexture): Boolean {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return false
        val config = choose(samples = 4) ?: choose(samples = 0) ?: return false
        context = EGL14.eglCreateContext(
            display,
            config,
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
            0,
        )
        if (context == EGL14.EGL_NO_CONTEXT) return false
        surface = EGL14.eglCreateWindowSurface(display, config, window, intArrayOf(EGL14.EGL_NONE), 0)
        if (surface == EGL14.EGL_NO_SURFACE) return false
        return EGL14.eglMakeCurrent(display, surface, surface, context)
    }

    private fun choose(samples: Int): EGLConfig? {
        val attributes = mutableListOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
        )
        if (samples > 0) attributes += listOf(EGL14.EGL_SAMPLE_BUFFERS, 1, EGL14.EGL_SAMPLES, samples)
        attributes += EGL14.EGL_NONE
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val ok = EGL14.eglChooseConfig(display, attributes.toIntArray(), 0, configs, 0, 1, count, 0)
        return if (ok && count[0] > 0) configs[0] else null
    }

    fun swap(): Boolean = EGL14.eglSwapBuffers(display, surface)

    fun release() {
        if (display == EGL14.EGL_NO_DISPLAY) return
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        surface = EGL14.EGL_NO_SURFACE
        context = EGL14.EGL_NO_CONTEXT
        display = EGL14.EGL_NO_DISPLAY
    }
}

/** The mesh, its texture and the two shader passes: the ink hull, then the cel-shaded pack. */
private class Scene(context: Context) {
    private val vertexCount: Int
    private val indexCount: Int
    private val center = FloatArray(3)
    private val halfSize = FloatArray(3)
    private val buffers = IntArray(2)
    private val texture = IntArray(1)
    private val ink = program(INK_VERTEX, INK_FRAGMENT)
    private val cel = program(CEL_VERTEX, CEL_FRAGMENT)

    private val model = FloatArray(16)
    private val view = FloatArray(16)
    private val projection = FloatArray(16)
    private val viewModel = FloatArray(16)
    private val mvp = FloatArray(16)

    init {
        val bytes = context.assets.open(MESH).use { it.readBytes() }
        val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        check(String(bytes, 0, 4) == "KBM1") { "Not a booster mesh" }
        vertexCount = data.getInt(4)
        indexCount = data.getInt(8)
        for (i in 0..2) {
            val min = data.getFloat(12 + i * 4)
            val max = data.getFloat(24 + i * 4)
            center[i] = (min + max) / 2f
            halfSize[i] = (max - min) / 2f
        }
        val vertexBytes = vertexCount * STRIDE
        val vertices = ByteBuffer.allocateDirect(vertexBytes).order(ByteOrder.nativeOrder())
        vertices.put(bytes, HEADER, vertexBytes).flip()
        val indices = ByteBuffer.allocateDirect(indexCount * 2).order(ByteOrder.nativeOrder())
        indices.put(bytes, HEADER + vertexBytes, indexCount * 2).flip()
        GLES20.glGenBuffers(2, buffers, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffers[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, vertexBytes, vertices, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, buffers[1])
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, indexCount * 2, indices, GLES20.GL_STATIC_DRAW)

        val bitmap = context.assets.open(TEXTURE).use { BitmapFactory.decodeStream(it) }
            ?: error("Booster texture unreadable")
        GLES20.glGenTextures(1, texture, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        bitmap.recycle()
        check(GLES20.glGetError() == GLES20.GL_NO_ERROR) { "Booster upload failed" }
    }

    /** The pack is scaled to a height of 1; the camera sits far enough back for it to fill [FILL]. */
    private val scale get() = 0.5f / halfSize[1]
    private val distance get() = 0.5f / FILL / tan(Math.toRadians(FOV / 2.0)).toFloat()

    /** Its thin side is the one it faces you with: turn that axis towards the camera. */
    private val faceYaw get() = if (halfSize[0] < halfSize[2]) -90f else 0f

    fun draw(width: Int, height: Int, turn: Float, tilt: Float, sheen: Float, density: Float) {
        if (width == 0 || height == 0) return
        val aspect = width.toFloat() / height
        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)

        Matrix.perspectiveM(projection, 0, FOV, aspect, 0.1f, 10f)
        Matrix.setLookAtM(view, 0, 0f, 0f, distance, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.setIdentityM(model, 0)
        Matrix.rotateM(model, 0, -tilt, 1f, 0f, 0f)
        Matrix.rotateM(model, 0, turn + faceYaw, 0f, 1f, 0f)
        Matrix.scaleM(model, 0, scale, scale, scale)
        Matrix.translateM(model, 0, -center[0], -center[1], -center[2])
        Matrix.multiplyMM(viewModel, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, projection, 0, viewModel, 0)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffers[0])
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, buffers[1])

        // The ink: the back faces, pushed out along their normals by a fixed width on screen.
        GLES20.glCullFace(GLES20.GL_FRONT)
        GLES20.glUseProgram(ink)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(ink, "uMvp"), 1, false, mvp, 0)
        val line = INK_WIDTH * density * 2f
        GLES20.glUniform2f(GLES20.glGetUniformLocation(ink, "uLine"), line / width, line / height)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(ink, "uInk"), 0.07f, 0.07f, 0.08f)
        attributes(ink, uv = false)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0)

        // The pack itself, in flat bands.
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glUseProgram(cel)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(cel, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(cel, "uModel"), 1, false, model, 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(cel, "uLight"), -0.45f, 0.55f, 0.70f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cel, "uSheen"), sheen)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cel, "uScale"), scale)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(cel, "uBands"), BAND_LIT, BAND_MID)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture[0])
        GLES20.glUniform1i(GLES20.glGetUniformLocation(cel, "uTex"), 0)
        attributes(cel, uv = true)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    private fun attributes(program: Int, uv: Boolean) {
        fun bind(name: String, size: Int, offset: Int) {
            val at = GLES20.glGetAttribLocation(program, name)
            if (at < 0) return
            GLES20.glEnableVertexAttribArray(at)
            GLES20.glVertexAttribPointer(at, size, GLES20.GL_FLOAT, false, STRIDE, offset)
        }
        bind("aPos", 3, 0)
        bind("aNrm", 3, 12)
        if (uv) bind("aUv", 2, 24)
    }

    /** Where the pack's face sits in the view when it faces you, as fractions. */
    fun bounds(width: Int, height: Int): Rect {
        val thin = minOf(halfSize[0], halfSize[2]) * scale
        val wide = maxOf(halfSize[0], halfSize[2]) * scale
        val visible = 2f * (distance - thin) * tan(Math.toRadians(FOV / 2.0)).toFloat()
        val h = 1f / visible
        val w = wide * 2f / (visible * width.toFloat() / height.coerceAtLeast(1))
        return Rect(0.5f - w / 2f, 0.5f - h / 2f, 0.5f + w / 2f, 0.5f + h / 2f)
    }

    fun release() {
        GLES20.glDeleteBuffers(2, buffers, 0)
        GLES20.glDeleteTextures(1, texture, 0)
        GLES20.glDeleteProgram(ink)
        GLES20.glDeleteProgram(cel)
    }

    private companion object {
        const val HEADER = 36
        const val STRIDE = 32

        fun shader(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { GLES20.glGetShaderInfoLog(shader) }
            return shader
        }

        fun program(vertex: String, fragment: String): Int {
            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, vertex))
            GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, fragment))
            GLES20.glLinkProgram(program)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { GLES20.glGetProgramInfoLog(program) }
            return program
        }

        const val INK_VERTEX = """
            attribute vec3 aPos;
            attribute vec3 aNrm;
            uniform mat4 uMvp;
            uniform vec2 uLine;
            void main() {
                vec4 p = uMvp * vec4(aPos, 1.0);
                vec2 n = (uMvp * vec4(aNrm, 0.0)).xy;
                float l = length(n);
                if (l > 0.00001) p.xy += n / l * uLine * p.w;
                gl_Position = p;
            }
        """

        const val INK_FRAGMENT = """
            precision mediump float;
            uniform vec3 uInk;
            void main() { gl_FragColor = vec4(uInk, 1.0); }
        """

        const val CEL_VERTEX = """
            attribute vec3 aPos;
            attribute vec3 aNrm;
            attribute vec2 aUv;
            uniform mat4 uMvp;
            uniform mat4 uModel;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec3 vObject;
            void main() {
                vNormal = (uModel * vec4(aNrm, 0.0)).xyz;
                vUv = aUv;
                vObject = aPos;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        // Three flat bands of light with cool shadows, a hard specular dot and a diagonal sheen
        // stripe (a wide one and a thin one beside it, like a screentone highlight).
        const val CEL_FRAGMENT = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec3 uLight;
            uniform vec2 uBands;
            uniform float uSheen;
            uniform float uScale;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec3 vObject;
            void main() {
                vec3 n = normalize(vNormal);
                vec3 l = normalize(uLight);
                float d = dot(n, l);
                vec3 base = texture2D(uTex, vUv).rgb;
                vec3 color = base;
                if (d < uBands.x) color = base * vec3(0.80, 0.81, 0.86);
                if (d < uBands.y) color = base * vec3(0.60, 0.61, 0.70);
                float spec = pow(max(dot(n, normalize(l + vec3(0.0, 0.0, 1.0))), 0.0), 48.0);
                color = mix(color, vec3(1.0), step(0.55, spec) * 0.45);
                float s = (vObject.z + vObject.y * 0.6) * uScale;
                float stripe = step(abs(s - uSheen), 0.055) * 0.38 + step(abs(s - uSheen - 0.12), 0.014) * 0.30;
                stripe *= step(0.25, abs(n.z));
                color = mix(color, vec3(1.0), stripe);
                gl_FragColor = vec4(color, 1.0);
            }
        """
    }
}
