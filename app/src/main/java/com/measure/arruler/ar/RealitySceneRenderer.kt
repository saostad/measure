package com.measure.arruler.ar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import com.measure.arruler.model.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.min

enum class RealityTestScene(
    val title: String,
    val assetBaseName: String,
    val cameraPos: Vec3,
    val initialYaw: Float,
    val initialPitch: Float,
    val subjectDepthZ: Float,
    val floorY: Float,
    val subjectWidthMeters: Float,
    val subjectHeightMeters: Float,
    val referenceSummary: String
) {
    CHAIR(
        title = "Armchair (0.80m)",
        assetBaseName = "reality_chair",
        cameraPos = Vec3(0f, 0.72f, 0f),
        initialYaw = 0f,
        initialPitch = -0.05f,
        subjectDepthZ = -1.80f,
        floorY = 0f,
        subjectWidthMeters = 1.65f,
        subjectHeightMeters = 2.45f,
        referenceSummary = "Ref width: 0.80 m"
    ),
    CABINET(
        title = "Cabinet (0.75m H)",
        assetBaseName = "reality_cabinet",
        cameraPos = Vec3(0f, 0.78f, 0f),
        initialYaw = 0f,
        initialPitch = -0.06f,
        subjectDepthZ = -1.75f,
        floorY = 0f,
        subjectWidthMeters = 1.60f,
        subjectHeightMeters = 2.38f,
        referenceSummary = "Ref height: 0.75 m"
    ),
    POT(
        title = "Planter Pot (r=0.10m)",
        assetBaseName = "reality_pot",
        cameraPos = Vec3(0f, 0.98f, 0f),
        initialYaw = 0f,
        initialPitch = -0.10f,
        subjectDepthZ = -0.78f,
        floorY = 0.72f,
        subjectWidthMeters = 0.72f,
        subjectHeightMeters = 1.08f,
        referenceSummary = "Ref r=0.10m, H=0.15m"
    ),
    FRAME(
        title = "Wall Frame (90°)",
        assetBaseName = "reality_frame",
        cameraPos = Vec3(0f, 1.40f, 0f),
        initialYaw = 0f,
        initialPitch = 0.0f,
        subjectDepthZ = -1.60f,
        floorY = 0f,
        subjectWidthMeters = 1.48f,
        subjectHeightMeters = 2.20f,
        referenceSummary = "Ref corner: 90°"
    ),
    ROOM(
        title = "Room Hallway (3.5m)",
        assetBaseName = "reality_room",
        cameraPos = Vec3(0f, 1.35f, 0f),
        initialYaw = 0f,
        initialPitch = -0.12f,
        subjectDepthZ = -3.50f,
        floorY = 0f,
        subjectWidthMeters = 3.20f,
        subjectHeightMeters = 4.75f,
        referenceSummary = "Ref wall dist: 3.50 m"
    )
}

/**
 * Renders calibrated real-world photographs as 3D textured reality scenes inside OpenGL ES 3.0
 * for accurate emulator testing when ARCore hardware is unavailable.
 */
class RealitySceneRenderer(private val context: Context) {

    private var program = 0
    private var uViewProj = 0
    private var uTexture = 0
    private var aPosition = 0
    private var aTexCoord = 0

    private var textureId = -1
    private var loadedScene: RealityTestScene? = null

    private val posBuffer: FloatBuffer = ByteBuffer.allocateDirect(12 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private val uvBuffer: FloatBuffer = ByteBuffer.allocateDirect(8 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(floatArrayOf(
                0f, 1f,
                1f, 1f,
                0f, 0f,
                1f, 0f
            ))
            position(0)
        }

    fun createOnGlThread() {
        val vs = GlUtils.compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = GlUtils.compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GlUtils.linkProgram(vs, fs)
        uViewProj = GLES30.glGetUniformLocation(program, "u_ViewProj")
        uTexture = GLES30.glGetUniformLocation(program, "s_Texture")
        aPosition = GLES30.glGetAttribLocation(program, "a_Position")
        aTexCoord = GLES30.glGetAttribLocation(program, "a_TexCoord")

        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        textureId = ids[0]
        loadedScene = null
    }

    private fun ensureTextureLoaded(scene: RealityTestScene): Boolean {
        if (loadedScene == scene && textureId > 0) return true
        val bitmap = loadSceneBitmap(scene) ?: return false

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        bitmap.recycle()

        loadedScene = scene
        return true
    }

    private fun loadSceneBitmap(scene: RealityTestScene): Bitmap? {
        val candidates = listOf("${scene.assetBaseName}.png", "${scene.assetBaseName}.jpg")
        for (fileName in candidates) {
            try {
                context.assets.open(fileName).use { stream ->
                    return BitmapFactory.decodeStream(stream)
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun drawScene(scene: RealityTestScene, viewProj: FloatArray): Boolean {
        if (!ensureTextureLoaded(scene)) return false

        val halfW = scene.subjectWidthMeters * 0.5f
        val halfH = scene.subjectHeightMeters * 0.5f
        val centerY = scene.cameraPos.y
        val z = scene.subjectDepthZ

        val coords = floatArrayOf(
            -halfW, centerY - halfH, z,
            halfW, centerY - halfH, z,
            -halfW, centerY + halfH, z,
            halfW, centerY + halfH, z
        )
        posBuffer.position(0)
        posBuffer.put(coords)
        posBuffer.position(0)

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glUseProgram(program)
        GLES30.glUniformMatrix4fv(uViewProj, 1, false, viewProj, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glUniform1i(uTexture, 0)

        uvBuffer.position(0)
        GLES30.glVertexAttribPointer(aPosition, 3, GLES30.GL_FLOAT, false, 0, posBuffer)
        GLES30.glVertexAttribPointer(aTexCoord, 2, GLES30.GL_FLOAT, false, 0, uvBuffer)
        GLES30.glEnableVertexAttribArray(aPosition)
        GLES30.glEnableVertexAttribArray(aTexCoord)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(aPosition)
        GLES30.glDisableVertexAttribArray(aTexCoord)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        return true
    }

    /**
     * Calibrated metric raycast against the active reality test scene's subject plane and floor.
     */
    fun raycastScene(scene: RealityTestScene, origin: Vec3, dir: Vec3): Vec3? {
        var bestT = Float.MAX_VALUE

        // Intersect subject plane at z = scene.subjectDepthZ
        if (abs(dir.z) > 1e-4f) {
            val t = (scene.subjectDepthZ - origin.z) / dir.z
            if (t > 0.1f && t < bestT) {
                bestT = t
            }
        }

        // For ROOM hallway scene, also intersect floor plane y = 0 ahead of the far wall
        if (scene == RealityTestScene.ROOM && dir.y < -0.02f) {
            val tFloor = (scene.floorY - origin.y) / dir.y
            if (tFloor > 0.25f && tFloor < bestT) {
                val p = origin + dir * tFloor
                if (p.z >= scene.subjectDepthZ && p.z <= -0.25f) {
                    bestT = min(bestT, tFloor)
                }
            }
        }

        return if (bestT < Float.MAX_VALUE) origin + dir * bestT else null
    }

    companion object {
        private const val VERTEX_SHADER = """
            #version 300 es
            uniform mat4 u_ViewProj;
            in vec3 a_Position;
            in vec2 a_TexCoord;
            out vec2 v_TexCoord;
            void main() {
                gl_Position = u_ViewProj * vec4(a_Position, 1.0);
                v_TexCoord = a_TexCoord;
            }
        """

        private const val FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;
            uniform sampler2D s_Texture;
            in vec2 v_TexCoord;
            out vec4 fragColor;
            void main() {
                fragColor = texture(s_Texture, v_TexCoord);
            }
        """
    }
}
