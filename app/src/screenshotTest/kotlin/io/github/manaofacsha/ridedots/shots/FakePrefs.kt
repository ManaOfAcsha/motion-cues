package io.github.manaofacsha.ridedots.shots

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences

/** layoutlib 의 SharedPreferences 는 빈 껍데기라, 캡처용으로 메모리 저장소를 끼운다. */
class MemPrefs : SharedPreferences {
    private val m = HashMap<String, Any?>()
    override fun getAll(): MutableMap<String, *> = m
    override fun getString(k: String?, d: String?) = m[k] as String? ?: d
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(k: String?, d: MutableSet<String>?) = m[k] as MutableSet<String>? ?: d
    override fun getInt(k: String?, d: Int) = m[k] as Int? ?: d
    override fun getLong(k: String?, d: Long) = m[k] as Long? ?: d
    override fun getFloat(k: String?, d: Float) = m[k] as Float? ?: d
    override fun getBoolean(k: String?, d: Boolean) = m[k] as Boolean? ?: d
    override fun contains(k: String?) = m.containsKey(k)
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        val p = HashMap<String, Any?>(); val r = HashSet<String>(); var clear = false
        override fun putString(k: String, v: String?) = apply { p[k] = v }
        override fun putStringSet(k: String, v: MutableSet<String>?) = apply { p[k] = v }
        override fun putInt(k: String, v: Int) = apply { p[k] = v }
        override fun putLong(k: String, v: Long) = apply { p[k] = v }
        override fun putFloat(k: String, v: Float) = apply { p[k] = v }
        override fun putBoolean(k: String, v: Boolean) = apply { p[k] = v }
        override fun remove(k: String) = apply { r += k }
        override fun clear() = apply { clear = true }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() { if (clear) m.clear(); r.forEach { m.remove(it) }; m.putAll(p) }
    }
}

class PrefsContext(base: Context) : ContextWrapper(base) {
    private val sp = MemPrefs()
    override fun getApplicationContext(): Context = this
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = sp
}
