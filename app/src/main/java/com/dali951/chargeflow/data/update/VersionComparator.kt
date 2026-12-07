package com.dali951.chargeflow.data.update

object VersionComparator {
    data class SemVer(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val preRelease: String? = null,
    ) : Comparable<SemVer> {
        override fun compareTo(other: SemVer): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)
            return when {
                preRelease == null && other.preRelease == null -> 0
                preRelease == null -> 1 // stable > prerelease
                other.preRelease == null -> -1
                else -> preRelease.compareTo(other.preRelease)
            }
        }
    }

    fun parse(raw: String): SemVer? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return null
        val plusIdx = cleaned.indexOf('+')
        val noBuild = if (plusIdx >= 0) cleaned.substring(0, plusIdx) else cleaned
        val dashIdx = noBuild.indexOf('-')
        val core = if (dashIdx >= 0) noBuild.substring(0, dashIdx) else noBuild
        val pre = if (dashIdx >= 0) noBuild.substring(dashIdx + 1).takeIf { it.isNotBlank() } else null
        val parts = core.split('.')
        if (parts.isEmpty() || parts.size > 4) return null
        val nums = parts.map { it.toIntOrNull() ?: return null }
        return SemVer(
            major = nums.getOrElse(0) { 0 },
            minor = nums.getOrElse(1) { 0 },
            patch = nums.getOrElse(2) { 0 },
            preRelease = pre,
        )
    }

    fun isNewer(remoteTag: String, currentVersion: String): Boolean {
        val remote = parse(remoteTag) ?: return false
        val current = parse(currentVersion) ?: return false
        return remote > current
    }
}
