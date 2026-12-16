package io.github.ios27cc.module.hook

import io.github.ios27cc.core.capability.HookRole
import io.github.ios27cc.core.capability.ProbeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

private class SignatureProbeFixture {
    @Suppress("unused")
    private fun accept(value: String, count: Int): String = value.repeat(count)

    @Suppress("unused")
    private var stored: Long = 0L
}

class SignatureProbeTest {
    private val probe = SignatureProbe(javaClass.classLoader)

    @Test
    fun resolvesDeclaredMethodByExactNameAndSignature() {
        val result = probe.resolve(
            MemberSpec(
                SignatureProbeFixture::class.java.name,
                "accept",
                listOf("java.lang.String", "int"),
                HookRole.HOOK,
            ),
        )
        assertEquals(ProbeStatus.FOUND, result.status)
        assertNotNull(result.member)
    }

    @Test
    fun detectsSignatureMismatchInsteadOfHookingAnOverload() {
        val result = probe.resolve(
            MemberSpec(
                SignatureProbeFixture::class.java.name,
                "accept",
                listOf("java.lang.String"),
                HookRole.HOOK,
            ),
        )
        assertEquals(ProbeStatus.SIGNATURE_MISMATCH, result.status)
    }

    @Test
    fun resolvesFieldWithExactType() {
        val result = probe.resolve(
            MemberSpec(
                SignatureProbeFixture::class.java.name,
                "stored",
                listOf("long"),
                HookRole.FIELD,
            ),
        )
        assertEquals(ProbeStatus.FOUND, result.status)
    }

    @Test
    fun rejectsFieldWithWrongType() {
        val result = probe.resolve(
            MemberSpec(
                SignatureProbeFixture::class.java.name,
                "stored",
                listOf("int"),
                HookRole.FIELD,
            ),
        )
        assertEquals(ProbeStatus.SIGNATURE_MISMATCH, result.status)
    }

    @Test
    fun missingClassIsReportedWithoutThrowing() {
        val result = probe.resolve(
            MemberSpec("example.missing.SystemUiClass", "method", emptyList(), HookRole.HOOK),
        )
        assertEquals(ProbeStatus.MISSING_CLASS, result.status)
    }
}
