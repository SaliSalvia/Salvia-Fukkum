package com.salvia.fukkum

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Required BroadcastReceiver for Android Default SMS App (WAP_PUSH_DELIVER).
 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Minimal compliant stub required for RoleManager.ROLE_SMS eligibility.
    }
}
