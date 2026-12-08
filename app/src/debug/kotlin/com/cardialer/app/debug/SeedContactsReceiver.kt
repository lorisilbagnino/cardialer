package com.cardialer.app.debug

import android.content.BroadcastReceiver
import android.content.ContentProviderOperation
import android.content.Context
import android.content.Intent
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.RawContacts
import android.util.Log
import kotlin.concurrent.thread

/** Crea o cancella contatti di prova (solo build debug). */
class SeedContactsReceiver : BroadcastReceiver() {

    private data class Seed(val name: String, val account: Account, val numbers: List<Pair<String, Int>>, val starred: Boolean = false)

    private enum class Account(val type: String?, val accountName: String?) {
        LOCAL(null, null),
        BLUETOOTH("com.android.bluetooth.pbapsync", "00:11:22:33:44:55"),
        GOOGLE("com.google", "demo@example.com"),
    }

    private val m = Phone.TYPE_MOBILE
    private val h = Phone.TYPE_HOME
    private val w = Phone.TYPE_WORK

    private val seeds = listOf(
        Seed("Mario Rossi", Account.BLUETOOTH, listOf("+39 333 1234567" to m, "030 2345678" to h, "02 87654321" to w), starred = true),
        Seed("Mario Rossi", Account.GOOGLE, listOf("3331234567" to m)), // doppione: va unito
        Seed("Giulia Bianchi", Account.BLUETOOTH, listOf("+39 347 7654321" to m), starred = true),
        Seed("Luca Verdi", Account.BLUETOOTH, listOf("348 1112233" to m, "030 9988776" to w)),
        Seed("Anna Ferrari", Account.BLUETOOTH, listOf("+39 339 4455667" to m)),
        Seed("Nicolò D'Àngelo", Account.BLUETOOTH, listOf("335 6677889" to m)),
        Seed("Èlena Russo", Account.BLUETOOTH, listOf("366 1234000" to m, "045 112233" to h)),
        Seed("Francesca Romano", Account.LOCAL, listOf("320 5556677" to m)),
        Seed("Officina Gatti", Account.LOCAL, listOf("030 7766554" to w)),
        Seed("Soccorso stradale", Account.LOCAL, listOf("803 116" to w)),
        Seed("Paolo Colombo", Account.GOOGLE, listOf("+39 328 9090909" to m, "02 1234 5678" to w)),
        Seed("Sara Ricci", Account.GOOGLE, listOf("392 3344556" to m)),
        Seed("Alessandro Marino", Account.BLUETOOTH, listOf("340 1010101" to m)),
        Seed("Beatrice Greco", Account.BLUETOOTH, listOf("349 2020202" to m)),
        Seed("Carlo Bruno", Account.BLUETOOTH, listOf("331 3030303" to m)),
        Seed("Davide Galli", Account.BLUETOOTH, listOf("380 4040404" to m)),
        Seed("Emma Conti", Account.BLUETOOTH, listOf("388 5050505" to m)),
        Seed("Federico De Luca", Account.BLUETOOTH, listOf("329 6060606" to m, "030 6060606" to h)),
        Seed("Giorgio Mancini", Account.BLUETOOTH, listOf("334 7070707" to m)),
        Seed("Ilaria Costa", Account.BLUETOOTH, listOf("345 8080808" to m)),
        Seed("Jacopo Giordano", Account.BLUETOOTH, listOf("346 9090909" to m)),
        Seed("Laura Rizzo", Account.BLUETOOTH, listOf("347 1212121" to m)),
        Seed("Matteo Lombardi", Account.BLUETOOTH, listOf("348 2323232" to m)),
        Seed("Nadia Moretti", Account.BLUETOOTH, listOf("349 3434343" to m)),
        Seed("Oscar Barbieri", Account.BLUETOOTH, listOf("350 4545454" to m)),
        Seed("Pietro Fontana", Account.BLUETOOTH, listOf("351 5656565" to m)),
        Seed("Quirino Santoro", Account.BLUETOOTH, listOf("352 6767676" to m)),
        Seed("Roberta Mariani", Account.BLUETOOTH, listOf("353 7878787" to m)),
        Seed("Stefano Rinaldi", Account.BLUETOOTH, listOf("354 8989898" to m)),
        Seed("Tommaso Caruso", Account.BLUETOOTH, listOf("355 9898989" to m)),
        Seed("Ugo Ferrara", Account.BLUETOOTH, listOf("356 8787878" to m)),
        Seed("Valentina Galli", Account.BLUETOOTH, listOf("357 7676767" to m)),
        Seed("Walter Martini", Account.BLUETOOTH, listOf("358 6565656" to m)),
        Seed("Zoe Leone", Account.BLUETOOTH, listOf("359 5454545" to m)),
    )

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        thread {
            try {
                val resolver = context.contentResolver
                if (intent.action == ACTION_SEED_CALLS) {
                    seedCalls(context)
                    Log.i(TAG, "${intent.action} done")
                    return@thread
                }
                resolver.delete(RawContacts.CONTENT_URI.buildUpon().appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true").build(), "${RawContacts.SOURCE_ID} LIKE 'cardialer-seed-%'", null)
                if (intent.action == ACTION_SEED) {
                    val ops = ArrayList<ContentProviderOperation>()
                    seeds.forEachIndexed { i, seed ->
                        val back = ops.size
                        ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                            .withValue(RawContacts.ACCOUNT_TYPE, seed.account.type)
                            .withValue(RawContacts.ACCOUNT_NAME, seed.account.accountName)
                            .withValue(RawContacts.SOURCE_ID, "cardialer-seed-$i")
                            .withValue(RawContacts.STARRED, if (seed.starred) 1 else 0)
                            .build()
                        ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, back)
                            .withValue(ContactsContract.Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                            .withValue(StructuredName.DISPLAY_NAME, seed.name)
                            .build()
                        seed.numbers.forEach { (number, type) ->
                            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, back)
                                .withValue(ContactsContract.Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                                .withValue(Phone.NUMBER, number)
                                .withValue(Phone.TYPE, type)
                                .build()
                        }
                    }
                    resolver.applyBatch(ContactsContract.AUTHORITY, ops)
                }
                Log.i(TAG, "${intent.action} done")
            } catch (e: Exception) {
                Log.e(TAG, "seed failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private fun seedCalls(context: Context) {
        val now = System.currentTimeMillis()
        val h = 3_600_000L
        val calls = listOf(
            Triple("+393331234567", CallLog.Calls.OUTGOING_TYPE, now - 1 * h) to 125L,
            Triple("3331234567", CallLog.Calls.OUTGOING_TYPE, now - 2 * h) to 40L,
            Triple("+393477654321", CallLog.Calls.MISSED_TYPE, now - 3 * h) to 0L,
            Triple("0307766554", CallLog.Calls.INCOMING_TYPE, now - 5 * h) to 310L,
            Triple("+393409999999", CallLog.Calls.MISSED_TYPE, now - 26 * h) to 0L,
            Triple("3486677889", CallLog.Calls.INCOMING_TYPE, now - 28 * h) to 62L,
            Triple("3356677889", CallLog.Calls.OUTGOING_TYPE, now - 50 * h) to 15L,
            Triple("803116", CallLog.Calls.OUTGOING_TYPE, now - 75 * h) to 420L,
        )
        calls.forEach { (c, duration) ->
            context.contentResolver.insert(
                CallLog.Calls.CONTENT_URI,
                android.content.ContentValues().apply {
                    put(CallLog.Calls.NUMBER, c.first)
                    put(CallLog.Calls.TYPE, c.second)
                    put(CallLog.Calls.DATE, c.third)
                    put(CallLog.Calls.DURATION, duration)
                    put(CallLog.Calls.NEW, 0)
                },
            )
        }
    }

    private companion object {
        const val ACTION_SEED_CALLS = "com.cardialer.debug.SEED_CALLS"

        const val TAG = "CarDialerSeed"
        const val ACTION_SEED = "com.cardialer.debug.SEED"
    }
}
