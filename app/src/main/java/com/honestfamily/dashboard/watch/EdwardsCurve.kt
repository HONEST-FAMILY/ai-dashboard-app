package com.honestfamily.dashboard.watch

import java.math.BigInteger

object EdwardsCurve {
    class Point(val x: BigInteger, val y: BigInteger, val z: BigInteger, val t: BigInteger)

    private const val SIZE = 32
    private val ONE = BigInteger.ONE
    private val TWO = BigInteger.valueOf(2)
    private val PRIME = ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val D = BigInteger.valueOf(-121665).multiply(BigInteger.valueOf(121666).modInverse(PRIME)).mod(PRIME)
    private val D2 = D.shiftLeft(1).mod(PRIME)
    private val ROOT = TWO.modPow(PRIME.subtract(ONE).shiftRight(2), PRIME)
    private val HALF = PRIME.subtract(BigInteger.valueOf(5)).shiftRight(3)

    val ORDER: BigInteger = ONE.shiftLeft(252).add(BigInteger("27742317777372353535851937790883648493"))
    val ZERO = Point(BigInteger.ZERO, ONE, ONE, BigInteger.ZERO)
    val BASE = point("5866666666666666666666666666666666666666666666666666666666666666")

    fun point(hex: String): Point = decode(bytes(hex))!!

    fun add(a: Point, b: Point): Point {
        val p = a.y.subtract(a.x).multiply(b.y.subtract(b.x)).mod(PRIME)
        val q = a.y.add(a.x).multiply(b.y.add(b.x)).mod(PRIME)
        val r = a.t.multiply(D2).mod(PRIME).multiply(b.t).mod(PRIME)
        val s = a.z.shiftLeft(1).multiply(b.z).mod(PRIME)
        val e = q.subtract(p)
        val f = s.subtract(r)
        val g = s.add(r)
        val h = q.add(p)
        return Point(e.multiply(f).mod(PRIME), g.multiply(h).mod(PRIME), f.multiply(g).mod(PRIME), e.multiply(h).mod(PRIME))
    }

    fun negate(a: Point): Point = Point(PRIME.subtract(a.x).mod(PRIME), a.y, a.z, PRIME.subtract(a.t).mod(PRIME))

    fun multiply(times: BigInteger, a: Point): Point {
        var sum = ZERO
        for (bit in times.bitLength() - 1 downTo 0) {
            sum = add(sum, sum)
            if (times.testBit(bit)) sum = add(sum, a)
        }
        return sum
    }

    fun encode(a: Point): ByteArray {
        val inverse = a.z.modInverse(PRIME)
        val x = a.x.multiply(inverse).mod(PRIME)
        val y = a.y.multiply(inverse).mod(PRIME)
        return little(if (x.testBit(0)) y.setBit(255) else y)
    }

    fun decode(raw: ByteArray): Point? {
        if (raw.size != SIZE) return null
        val all = number(raw)
        val y = all.clearBit(255).mod(PRIME)
        val square = y.multiply(y).mod(PRIME)
        val u = square.subtract(ONE).mod(PRIME)
        val v = D.multiply(square).add(ONE).mod(PRIME)
        val v3 = v.multiply(v).mod(PRIME).multiply(v).mod(PRIME)
        val v7 = v3.multiply(v3).mod(PRIME).multiply(v).mod(PRIME)
        var x = u.multiply(v3).mod(PRIME).multiply(u.multiply(v7).mod(PRIME).modPow(HALF, PRIME)).mod(PRIME)
        val check = v.multiply(x).mod(PRIME).multiply(x).mod(PRIME)
        if (check != u) {
            if (check != PRIME.subtract(u).mod(PRIME)) return null
            x = x.multiply(ROOT).mod(PRIME)
        }
        if (x.testBit(0) != all.testBit(255)) x = PRIME.subtract(x).mod(PRIME)
        return Point(x, y, ONE, x.multiply(y).mod(PRIME))
    }

    fun number(raw: ByteArray): BigInteger = BigInteger(1, raw.reversedArray())

    private fun little(value: BigInteger): ByteArray {
        val big = value.toByteArray()
        return ByteArray(SIZE) { i -> if (i < big.size) big[big.size - 1 - i] else 0 }
    }

    private fun bytes(hex: String): ByteArray = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
