package com.cityline.game.ui

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import com.cityline.game.engine.GameEngine
import com.cityline.game.gl.City3DRenderer
import com.cityline.game.model.GamePhase
import com.cityline.game.model.HudSnapshot
import kotlin.math.abs

/**
 * Hardware-accelerated OpenGL ES 3.0 GLSurfaceView handling smooth free-drag
 * hover-craft steering, upward hover-jump, and downward aero-skim / fast-drop.
 * Dispatches all mutations cleanly onto the GL thread via queueEvent.
 */
@SuppressLint("ViewConstructor")
class City3DGLSurfaceView(
    context: Context,
    private val engine: GameEngine,
    private val onHudUpdated: (HudSnapshot) -> Unit
) : GLSurfaceView(context) {

    private val renderer: City3DRenderer
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var vertAccum = 0f
    private var vertGestureFired = false
    private val density = context.resources.displayMetrics.density

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = true
        renderer = City3DRenderer(
            context = context.applicationContext,
            engine = engine,
            onHudSnapshot = { snap -> post { onHudUpdated(snap) } }
        )
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        isFocusable = true
        isClickable = true
    }

    fun runOnEngine(block: () -> Unit) {
        queueEvent {
            block()
            val snap = engine.buildHudSnapshot()
            post { onHudUpdated(snap) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val inHangarShowcase = (engine.phase == GamePhase.TITLE && engine.hangarShowcaseActive)
        if (engine.phase != GamePhase.PLAYING && !inHangarShowcase) {
            activePointerId = MotionEvent.INVALID_POINTER_ID
            return false
        }

        val verticalThreshold = 34f * density

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastTouchX = event.x
                lastTouchY = event.y
                vertAccum = 0f
                vertGestureFired = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val ptrIndex = event.findPointerIndex(activePointerId)
                if (ptrIndex < 0) return true
                val x = event.getX(ptrIndex)
                val y = event.getY(ptrIndex)
                val dx = x - lastTouchX
                val dy = y - lastTouchY
                lastTouchX = x
                lastTouchY = y

                if (inHangarShowcase) {
                    if (abs(dx) > 0.25f) {
                        queueEvent { engine.spinHangarByDegrees(dx * 0.48f) }
                    }
                    return true
                }

                // Continuous free-drag horizontal steering scaled to screen width
                if (abs(dx) > 0.25f) {
                    val w = width.coerceAtLeast(1).toFloat()
                    val worldDx = (dx / (w * 0.37f)) * 1.18f
                    queueEvent { engine.steerByWorldDelta(worldDx) }
                }

                // Bidirectional vertical flicks (Up = Hover Jump, Down = Aero-Skim / Fast Drop)
                if (abs(dy) > 1.2f) {
                    if ((vertAccum < 0f && dy > 0f) || (vertAccum > 0f && dy < 0f)) {
                        vertAccum = 0f
                        vertGestureFired = false
                    }
                    vertAccum += dy
                    if (!vertGestureFired) {
                        if (vertAccum <= -verticalThreshold) {
                            vertGestureFired = true
                            queueEvent { engine.triggerJump() }
                        } else if (vertAccum >= verticalThreshold) {
                            vertGestureFired = true
                            queueEvent { engine.triggerSlide() }
                        }
                    }
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val pointerIndex = event.actionIndex
                val pointerId = event.getPointerId(pointerIndex)
                if (pointerId == activePointerId) {
                    val newIdx = if (pointerIndex == 0) 1 else 0
                    if (newIdx < event.pointerCount) {
                        activePointerId = event.getPointerId(newIdx)
                        lastTouchX = event.getX(newIdx)
                        lastTouchY = event.getY(newIdx)
                    } else {
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
                vertAccum = 0f
                vertGestureFired = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun releaseGl() {
        queueEvent { renderer.release() }
    }
}
