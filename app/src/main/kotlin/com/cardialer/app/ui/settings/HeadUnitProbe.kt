package com.cardialer.app.ui.settings

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.lang.reflect.Modifier
import java.util.concurrent.TimeUnit

/** Famiglia di autoradio, riconosciuta dalle app di sistema. */
enum class HeadUnitFamily(val label: String, val supported: Boolean) {
    FYT("FYT (com.syu)", true),
    MICRONTEK("Microntek MTCD/MTCE", false),
    TOPWAY("TopWay TS10/TS18", false),
    GOC("modulo goc (Goodocom)", false),
    HCT("HCT", false),
    NWD("NWD", false),
    AOSP_HFP("Android standard (HFP client)", true),
}

/** App di sistema legata al telefono Bluetooth, con i servizi e le interfacce che espone. */
data class VendorApp(
    val packageName: String,
    val version: String,
    val services: List<String>,
    val receivers: Int,
    val interfaces: List<String>,
)

data class HeadUnitReport(
    val families: List<HeadUnitFamily>,
    val hfpClient: Boolean?,
    val pbapClient: Boolean?,
    val properties: List<String>,
    val apps: List<VendorApp>,
) {
    val supported: Boolean get() = families.any { it.supported }

    /** Testo per la segnalazione: in testa le informazioni più utili. */
    fun summary(): String = buildString {
        appendLine("Famiglia: ${families.joinToString { it.label }.ifEmpty { "non riconosciuta" }}")
        appendLine("HFP client Android: ${yesNo(hfpClient)}, PBAP client: ${yesNo(pbapClient)}")
        appendLine("Marca: ${Build.BRAND}, scheda: ${Build.BOARD}, prodotto: ${Build.PRODUCT}")
        apps.forEach { appendLine("App: ${it.packageName} ${it.version}, ${it.services.size} servizi, ${it.receivers} ricevitori") }
    }

    /** Dettagli: proprietà, servizi e interfacce (i primi a essere tagliati se il testo è lungo). */
    fun details(): List<String> = buildList {
        addAll(properties.map { "prop $it" })
        apps.forEach { app ->
            add("== ${app.packageName}")
            app.services.forEach { add("servizio $it") }
            addAll(app.interfaces)
        }
    }

    private fun yesNo(value: Boolean?) = when (value) {
        true -> "sì"
        false -> "no"
        null -> "?"
    }
}

/**
 * Riconosce l'autoradio e raccoglie, in sola lettura, come è fatta la sua parte telefono:
 * app Bluetooth di sistema, servizi esposti e metodi delle interfacce AIDL (con i codici delle
 * transazioni). Non chiama nessun servizio: serve a scrivere un adattatore per le autoradio non
 * ancora supportate partendo dai dati veri invece che da ipotesi.
 */
object HeadUnitProbe {
    private val FAMILY_PREFIXES = listOf(
        "com.syu." to HeadUnitFamily.FYT,
        "com.microntek." to HeadUnitFamily.MICRONTEK,
        "android.microntek." to HeadUnitFamily.MICRONTEK,
        "com.tw." to HeadUnitFamily.TOPWAY,
        "com.goodocom." to HeadUnitFamily.GOC,
        "com.hct." to HeadUnitFamily.HCT,
        "com.nwd." to HeadUnitFamily.NWD,
    )

    /** Nomi che fanno pensare al telefono Bluetooth dell'autoradio. */
    private val PHONE_HINT = Regex("(bt|bluetooth|phone|dial|goc|mtc|handsfree|hfp|pbap)", RegexOption.IGNORE_CASE)

    private val PROPERTY_HINT = Regex(
        "^\\[(ro\\.board\\.platform|ro\\.product\\.(brand|board|manufacturer|model|device)|ro\\.build\\.display\\.id|" +
            ".*(fyt|syu|mtc|microntek|hct|topway|teyes|customer|mcu|bt\\.|bluetooth).*)\\]",
        RegexOption.IGNORE_CASE,
    )

    private const val MAX_APPS = 8
    private const val MAX_METHODS = 60
    private const val MAX_TRANSACTION = 300

    /** Da chiamare fuori dal thread principale: legge i pacchetti e il codice delle app di sistema. */
    fun run(context: Context): HeadUnitReport {
        val pm = context.packageManager
        val installed = runCatching { pm.getInstalledPackages(0) }.getOrDefault(emptyList())
        val systemPackages = installed.filter { it.applicationInfo?.flags?.and(ApplicationInfo.FLAG_SYSTEM) != 0 }
        val families = mutableSetOf<HeadUnitFamily>()
        systemPackages.forEach { p -> FAMILY_PREFIXES.firstOrNull { p.packageName.startsWith(it.first) }?.let { families += it.second } }
        val hfp = bluetoothProfile(pm, "profile_supported_hfpclient")
        val pbap = bluetoothProfile(pm, "profile_supported_pbapclient")
        if (hfp == true) families += HeadUnitFamily.AOSP_HFP

        val vendor = systemPackages
            .filter { p ->
                val name = p.packageName
                !name.startsWith("com.android.") && !name.startsWith("com.google.") && !name.startsWith("android.") ||
                    name.startsWith("android.microntek.")
            }
            .filter { p -> FAMILY_PREFIXES.any { p.packageName.startsWith(it.first) } || PHONE_HINT.containsMatchIn(p.packageName) }
            .sortedByDescending { p -> FAMILY_PREFIXES.any { p.packageName.startsWith(it.first) } }
            .take(MAX_APPS)
            .map { describe(context, pm, it) }

        return HeadUnitReport(families.sortedBy { it.ordinal }, hfp, pbap, properties(), vendor)
    }

    /** Profilo attivo nello stack Bluetooth di Android (risorsa di configurazione dell'app Bluetooth). */
    private fun bluetoothProfile(pm: PackageManager, name: String): Boolean? {
        for (pkg in listOf("com.android.bluetooth", "com.google.android.bluetooth")) {
            val res = runCatching { pm.getResourcesForApplication(pkg) }.getOrNull() ?: continue
            val id = res.getIdentifier(name, "bool", pkg)
            if (id != 0) return runCatching { res.getBoolean(id) }.getOrNull()
        }
        return null
    }

    private fun describe(context: Context, pm: PackageManager, info: PackageInfo): VendorApp {
        @Suppress("DEPRECATION")
        val full = runCatching {
            pm.getPackageInfo(info.packageName, PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS)
        }.getOrNull()
        val services = full?.services.orEmpty().map { s ->
            s.name.removePrefix(info.packageName) + (if (s.exported) " (esportato)" else "") +
                (s.permission?.let { " perm $it" } ?: "")
        }
        return VendorApp(
            packageName = info.packageName,
            version = "${info.versionName} (${versionCode(info)})",
            services = services,
            receivers = full?.receivers?.size ?: 0,
            interfaces = interfaces(context, info),
        )
    }

    @Suppress("DEPRECATION")
    private fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    /**
     * Interfacce AIDL dell'app: per ogni classe `…$Stub`, i metodi con i codici di transazione
     * (campi `TRANSACTION_*`, se l'offuscamento li ha lasciati) o almeno le firme.
     */
    private fun interfaces(context: Context, info: PackageInfo): List<String> = runCatching {
        val apk = info.applicationInfo?.sourceDir ?: return emptyList()
        val pkgContext = context.createPackageContext(
            info.packageName,
            Context.CONTEXT_INCLUDE_CODE or Context.CONTEXT_IGNORE_SECURITY,
        )
        @Suppress("DEPRECATION")
        val stubs = dalvik.system.DexFile(apk).entries().toList().filter { it.endsWith("\$Stub") }
        stubs.flatMap { stubName -> describeStub(pkgContext.classLoader, stubName) }
    }.getOrElse { listOf("interfacce non leggibili: ${it.javaClass.simpleName}") }

    private fun describeStub(loader: ClassLoader, stubName: String): List<String> = runCatching {
        val stub = Class.forName(stubName, false, loader)
        val iface = stub.interfaces.firstOrNull { it.name == stubName.removeSuffix("\$Stub") }
            ?: Class.forName(stubName.removeSuffix("\$Stub"), false, loader)
        val descriptor = runCatching {
            stub.getDeclaredField("DESCRIPTOR").apply { isAccessible = true }.get(null) as? String
        }.getOrNull()
        val codes = stub.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.name.startsWith("TRANSACTION_") && it.type == Int::class.javaPrimitiveType }
            .associate { f -> f.name.removePrefix("TRANSACTION_") to runCatching { f.apply { isAccessible = true }.getInt(null) }.getOrDefault(-1) }
            .ifEmpty { transactionNames(stub) }
        val methods = iface.declaredMethods.sortedBy { codes[it.name] ?: Int.MAX_VALUE }.take(MAX_METHODS).map { m ->
            val code = codes[m.name]?.let { "$it " }.orEmpty()
            "  $code${m.name}(${m.parameterTypes.joinToString(",") { it.simpleName }}): ${m.returnType.simpleName}"
        }
        listOf("aidl ${iface.name}" + (descriptor?.takeIf { it != iface.name }?.let { " [$it]" } ?: "")) + methods
    }.getOrElse { listOf("aidl $stubName: ${it.javaClass.simpleName}") }

    /** Codici dai nomi che gli stub AIDL recenti espongono con `getDefaultTransactionName(int)`. */
    private fun transactionNames(stub: Class<*>): Map<String, Int> = runCatching {
        val method = stub.getDeclaredMethod("getDefaultTransactionName", Int::class.javaPrimitiveType).apply { isAccessible = true }
        (1..MAX_TRANSACTION).mapNotNull { code -> (method.invoke(null, code) as? String)?.let { it to code } }.toMap()
    }.getOrDefault(emptyMap())

    /** Proprietà di sistema utili a riconoscere piattaforma e firmware (leggibili senza permessi). */
    private fun properties(): List<String> = runCatching {
        val p = ProcessBuilder("getprop").redirectErrorStream(true).start()
        val lines = p.inputStream.bufferedReader().readLines()
        p.waitFor(2, TimeUnit.SECONDS)
        lines.filter { PROPERTY_HINT.containsMatchIn(it) && !it.startsWith("[cache_key.") }.take(40)
    }.getOrDefault(emptyList())
}
