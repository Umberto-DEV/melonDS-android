package me.magnum.melonds.github.repositories

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import me.magnum.melonds.domain.model.Version
import me.magnum.melonds.utils.PackageManagerCompat
import java.security.MessageDigest

internal sealed interface NightlyChannel {
    data object Official : NightlyChannel
    data object Disabled : NightlyChannel
    data class Ud(val installed: Version) : NightlyChannel

    companion object {
        // Both public builds use the same application ID. Android still verifies each install.
        private const val OFFICIAL = "0493bb8749289f0304cc868489dd68b930c19ccc4dce2da876bfe6b9bdbabebc"
        private const val UD = "832a0223e29802245c0e9f8ca24c8358e7d21cfe0dbea347845fda751f950d86"
        private val numericVersion = Regex("""[0-9]{1,6}\.[0-9]{1,6}(?:\.[0-9]{1,6})?""")

        fun installed(context: Context): NightlyChannel = runCatching {
            val manager = context.packageManager
            val name = context.packageName
            val signer = PackageInfoCompat.getSignatures(manager, name).singleOrNull() ?: return Disabled
            val fingerprint = MessageDigest.getInstance("SHA-256").digest(signer.toByteArray()).toHexString()
            val version = PackageManagerCompat.getPackageInfo(manager, name, 0).versionName.orEmpty()
            select(name, fingerprint, version)
        }.getOrDefault(Disabled)

        fun select(packageName: String, fingerprint: String, version: String): NightlyChannel {
            if (packageName != "me.magnum.melonds.nightly") return Disabled
            if (fingerprint == OFFICIAL) return Official
            if (fingerprint != UD || !version.endsWith("-UD GH (NIGHTLY)")) return Disabled
            val installed = parse(version.removeSuffix("-UD GH (NIGHTLY)")) ?: return Disabled
            return Ud(installed)
        }

        fun parse(number: String): Version? =
            number.takeIf(numericVersion::matches)?.let { Version.fromString(it) }
    }
}
