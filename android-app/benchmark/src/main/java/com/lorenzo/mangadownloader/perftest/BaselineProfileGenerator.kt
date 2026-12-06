package com.lorenzo.mangadownloader.perftest

import android.os.SystemClock
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Genera il Baseline Profile: le classi e i metodi del percorso tipico (avvio → Home → tab →
 * Libreria → reader) che ART compila già all'installazione invece di eseguirli in JIT.
 *
 * Si lancia con `gradlew :app:generateBaselineProfile` sull'emulatore (API 33+); il profilo
 * finisce in app/src/main/generated/baselineProfiles/ e va committato. Rigenerarlo quando
 * l'avvio o le schermate principali cambiano molto: un profilo vecchio non rompe nulla, copre
 * solo meno codice.
 *
 * Nei giri di /perf viene saltato (perf.ps1 abilita solo le regole Macrobenchmark).
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        var prepared = false
        // Niente includeInStartupProfile: lo Startup Profile riordina il dex solo per l'avvio,
        // e con dentro tutto il percorso non darebbe nulla (solo un altro file da 7 MB).
        rule.collect(packageName = BenchData.TARGET_PACKAGE) {
            // Una volta sola: dati puliti + serie finte. Le iterazioni successive ripartono
            // dall'app già configurata (i popup del primo avvio non ci sono più).
            if (!prepared) {
                AppSetup.resetApp(device)
                prepared = true
            }
            pressHome()
            launchToHome()
            swipeUp(3)
            openTab("Cerca")
            openTab("Preferiti")
            openTab("Libreria")
            clickUntilText(BenchData.READER_SERIES, BenchData.READER_CHAPTER)
            device.findObject(By.text(BenchData.READER_CHAPTER)).click()
            SystemClock.sleep(2_000)
            device.waitForIdle()
            swipeUp(5)
        }
    }
}
