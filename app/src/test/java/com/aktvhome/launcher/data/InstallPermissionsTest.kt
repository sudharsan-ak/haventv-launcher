package com.aktvhome.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class InstallPermissionsTest {
    @Test fun readsUidMode() {
        assertEquals("allow", parseInstallMode("Uid mode: REQUEST_INSTALL_PACKAGES: allow"))
        assertEquals("deny", parseInstallMode("Uid mode: REQUEST_INSTALL_PACKAGES: deny"))
    }

    @Test fun prefersUidModeOverPackageMode() {
        assertEquals("deny", parseInstallMode(
            "Uid mode: REQUEST_INSTALL_PACKAGES: deny\nREQUEST_INSTALL_PACKAGES: allow; time=+1s ago"
        ))
    }

    @Test fun readsPlainModeAndDefault() {
        assertEquals("allow", parseInstallMode("REQUEST_INSTALL_PACKAGES: allow; time=+1s ago"))
        assertEquals("default", parseInstallMode("No operations.\nDefault mode: default"))
        assertEquals("ignore", parseInstallMode("REQUEST_INSTALL_PACKAGES: ignore"))
    }

    @Test(expected = IllegalStateException::class)
    fun rejectsUnexpectedOutput() {
        parseInstallMode("Error: No UID for package")
    }

    @Test(expected = IllegalStateException::class)
    fun rejectsConflictingUidModes() {
        parseInstallMode("Uid mode: REQUEST_INSTALL_PACKAGES: allow\nUid mode: REQUEST_INSTALL_PACKAGES: deny")
    }
}
