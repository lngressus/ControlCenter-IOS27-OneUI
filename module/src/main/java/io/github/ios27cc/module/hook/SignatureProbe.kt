package io.github.ios27cc.module.hook

import io.github.ios27cc.core.capability.HookPoint
import io.github.ios27cc.core.capability.HookRole
import io.github.ios27cc.core.capability.MangledName
import io.github.ios27cc.core.capability.ProbeResult
import io.github.ios27cc.core.capability.ProbeStatus
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Member
import java.lang.reflect.Method

/** A member to look up: the shape of a [HookPoint] without tying the probe to SystemUI. */
data class MemberSpec(
    val className: String,
    val memberName: String,
    val parameterTypes: List<String>,
    val role: HookRole,
) {
    companion object {
        fun of(point: HookPoint) = MemberSpec(point.className, point.memberName, point.parameterTypes, point.role)
    }
}

data class Resolution(val status: ProbeStatus, val member: Member?, val detail: String)

/**
 * Resolves members by exact name and parameter types before anything is hooked.
 *
 * When the exact Kotlin-mangled name is gone but a member with the same base name and identical
 * parameter types exists (the mangling hash changed in a firmware update), it is accepted as
 * [ProbeStatus.RELOCATED]. Anything else is reported and the dependent feature stays stock.
 */
class SignatureProbe(private val classLoader: ClassLoader) {

    fun resolve(spec: MemberSpec): Resolution {
        val owner = try {
            Class.forName(spec.className, false, classLoader)
        } catch (_: ClassNotFoundException) {
            return Resolution(ProbeStatus.MISSING_CLASS, null, spec.className)
        } catch (error: LinkageError) {
            return Resolution(ProbeStatus.ERROR, null, error.toString())
        }
        val types = try {
            spec.parameterTypes.map(::typeOf)
        } catch (error: ClassNotFoundException) {
            return Resolution(ProbeStatus.SIGNATURE_MISMATCH, null, "type not found: ${error.message}")
        } catch (error: LinkageError) {
            return Resolution(ProbeStatus.ERROR, null, error.toString())
        }
        return try {
            when (spec.role) {
                HookRole.FIELD -> resolveField(owner, spec.memberName, types.single())
                else -> if (spec.memberName == CONSTRUCTOR) resolveConstructor(owner, types) else resolveMethod(owner, spec.memberName, types)
            }
        } catch (error: SecurityException) {
            Resolution(ProbeStatus.ERROR, null, error.toString())
        } catch (error: LinkageError) {
            Resolution(ProbeStatus.ERROR, null, error.toString())
        }
    }

    fun probe(point: HookPoint): Pair<ProbeResult, Member?> {
        val resolution = resolve(MemberSpec.of(point))
        return ProbeResult(point, resolution.status, resolution.detail) to resolution.member
    }

    private fun resolveMethod(owner: Class<*>, name: String, types: List<Class<*>>): Resolution {
        val typeArray = types.toTypedArray()
        val exact = try {
            owner.getDeclaredMethod(name, *typeArray)
        } catch (_: NoSuchMethodException) {
            null
        }
        if (exact != null) {
            exact.isAccessible = true
            return Resolution(ProbeStatus.FOUND, exact, exact.name)
        }
        val methods: Array<Method> = owner.declaredMethods
        val base = MangledName.baseName(name)
        val relocated = methods.firstOrNull {
            it.name != name && MangledName.baseName(it.name) == base && it.parameterTypes.contentEquals(typeArray)
        }
        if (relocated != null) {
            relocated.isAccessible = true
            return Resolution(ProbeStatus.RELOCATED, relocated, relocated.name)
        }
        val sameName = methods.firstOrNull { it.name == name }
        if (sameName != null) {
            return Resolution(ProbeStatus.SIGNATURE_MISMATCH, null, describe(sameName.parameterTypes))
        }
        return Resolution(ProbeStatus.MISSING_MEMBER, null, name)
    }

    private fun resolveConstructor(owner: Class<*>, types: List<Class<*>>): Resolution {
        val typeArray = types.toTypedArray()
        val constructor: Constructor<*>? = try {
            owner.getDeclaredConstructor(*typeArray)
        } catch (_: NoSuchMethodException) {
            null
        }
        if (constructor != null) {
            constructor.isAccessible = true
            return Resolution(ProbeStatus.FOUND, constructor, CONSTRUCTOR)
        }
        val any = owner.declaredConstructors.firstOrNull()
        return if (any != null) Resolution(ProbeStatus.SIGNATURE_MISMATCH, null, describe(any.parameterTypes))
        else Resolution(ProbeStatus.MISSING_MEMBER, null, CONSTRUCTOR)
    }

    private fun resolveField(owner: Class<*>, name: String, type: Class<*>): Resolution {
        val field: Field = try {
            owner.getDeclaredField(name)
        } catch (_: NoSuchFieldException) {
            return Resolution(ProbeStatus.MISSING_MEMBER, null, name)
        }
        if (field.type != type) {
            return Resolution(ProbeStatus.SIGNATURE_MISMATCH, null, field.type.name)
        }
        field.isAccessible = true
        return Resolution(ProbeStatus.FOUND, field, field.name)
    }

    private fun typeOf(name: String): Class<*> {
        if (name.endsWith("[]")) {
            val component = typeOf(name.removeSuffix("[]"))
            return java.lang.reflect.Array.newInstance(component, 0).javaClass
        }
        return PRIMITIVES[name] ?: Class.forName(name, false, classLoader)
    }

    private fun describe(types: Array<Class<*>>): String = types.joinToString(prefix = "(", postfix = ")") { it.name }

    companion object {
        const val CONSTRUCTOR = "<init>"

        private val PRIMITIVES: Map<String, Class<*>> = mapOf(
            "boolean" to java.lang.Boolean.TYPE,
            "byte" to java.lang.Byte.TYPE,
            "char" to java.lang.Character.TYPE,
            "short" to java.lang.Short.TYPE,
            "int" to java.lang.Integer.TYPE,
            "long" to java.lang.Long.TYPE,
            "float" to java.lang.Float.TYPE,
            "double" to java.lang.Double.TYPE,
        )
    }
}

/** Probe results for every [HookPoint] plus the resolved members that are usable. */
class ProbeSet(val results: Map<HookPoint, ProbeResult>, private val members: Map<HookPoint, Member>) {
    fun method(point: HookPoint): Method? = members[point] as? Method
    fun constructor(point: HookPoint): Constructor<*>? = members[point] as? Constructor<*>
    fun field(point: HookPoint): Field? = members[point] as? Field
    fun usable(point: HookPoint): Boolean = results[point]?.status?.usable == true

    companion object {
        fun probeAll(probe: SignatureProbe, points: Collection<HookPoint> = HookPoint.entries): ProbeSet {
            val results = LinkedHashMap<HookPoint, ProbeResult>()
            val members = HashMap<HookPoint, Member>()
            for (point in points) {
                val (result, member) = probe.probe(point)
                results[point] = result
                if (member != null && result.status.usable) members[point] = member
            }
            return ProbeSet(results, members)
        }
    }
}
