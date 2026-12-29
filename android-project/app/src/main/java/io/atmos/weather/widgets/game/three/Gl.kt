package io.atmos.weather.widgets.game.three

import java.nio.ByteBuffer
import java.nio.FloatBuffer

/** The few calls of OpenGL ES 3.0 the game's world needs. The app passes them on to the driver; the workshop runs the same world on a computer to look at it. */
interface Gl {
    fun program(vertex: String, fragment: String): Int
    fun use(program: Int); fun loc(program: Int, name: String): Int
    fun i1(l: Int, a: Int); fun f1(l: Int, a: Float); fun f2(l: Int, a: Float, b: Float); fun f3(l: Int, a: Float, b: Float, c: Float); fun f4(l: Int, a: Float, b: Float, c: Float, d: Float)
    fun fv4(l: Int, count: Int, v: FloatArray); fun m4(l: Int, v: FloatArray)
    fun buffer(): Int; fun vao(): Int; fun bindVao(v: Int)
    /** [target] 0: vertices, 1: indices. */
    fun fill(target: Int, id: Int, data: ByteBuffer, moving: Boolean); fun bind(target: Int, id: Int)
    /** [type] 0 float, 1 signed byte normalised, 2 unsigned byte normalised, 3 unsigned short normalised, 4 unsigned byte as whole numbers. */
    fun attrib(index: Int, size: Int, type: Int, stride: Int, offset: Int, each: Int = 0)
    fun drawElements(count: Int, first: Int = 0); fun drawElementsInstanced(count: Int, first: Int, times: Int); fun drawArrays(mode: Int, first: Int, count: Int)
    fun texture(): Int; fun bindTexture(unit: Int, id: Int)
    /** [kind] 0 RGBA8, 1 depth for shadows, 2 R8, 3 RGBA16F, 4 depth. */
    fun image(id: Int, kind: Int, w: Int, h: Int, data: ByteBuffer?, repeat: Boolean, mips: Boolean, near: Boolean = false)
    fun part(id: Int, x: Int, y: Int, w: Int, h: Int, data: ByteBuffer, mips: Boolean)
    fun frame(): Int; fun bindFrame(id: Int); fun attach(texture: Int, depth: Boolean); fun attachMulti(w: Int, h: Int, samples: Int, half: Boolean): IntArray
    fun resolve(from: Int, to: Int, w: Int, h: Int); /** The same for how far away everything is; false where the chip cannot. */ fun resolveDepth(from: Int, to: Int, w: Int, h: Int): Boolean; fun complete(): Boolean; fun noColor()
    fun viewport(x: Int, y: Int, w: Int, h: Int); fun clear(r: Float, g: Float, b: Float, a: Float, color: Boolean = true, depth: Boolean = true)
    fun depth(test: Boolean, write: Boolean); /** 0 off, 1 alpha, 2 adding, 3 premultiplied into a picture that nothing is seen through, 4 premultiplied into one the page is seen through: only there how much is covered is written down too. */ fun blend(mode: Int); /** 0 both sides, 1 front only, 2 back only. */ fun faces(mode: Int); fun offset(on: Boolean)
    fun forget(depthOnly: Boolean); fun delete(buffers: IntArray, textures: IntArray, frames: IntArray, vaos: IntArray, programs: IntArray, renderbuffers: IntArray)
    fun halfFloat(): Boolean; fun error(): Int; fun name(): String
    fun floats(b: FloatBuffer): FloatBuffer = b
}
