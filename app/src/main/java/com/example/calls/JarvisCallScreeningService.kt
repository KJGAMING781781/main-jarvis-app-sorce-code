package com.example.calls

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.annotation.RequiresApi
import com.example.JarvisApplication

/**
 * Android CallScreeningService hook (API 29+) that receives reliable incoming caller handle details
 * even on OEM skins (Xiaomi/Redmi/Samsung/OnePlus) when the user grants the Call Screening role.
 * Never blocks or alters calls itself; passes caller details to IncomingCallCoordinator.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class JarvisCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val isIncoming = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            callDetails.callDirection == Call.Details.DIRECTION_INCOMING
        } else {
            true
        }

        if (isIncoming) {
            val number = callDetails.handle?.schemeSpecificPart
            val callerDisplay = callDetails.callerDisplayName?.takeIf { it.isNotBlank() }
            val app = applicationContext as? JarvisApplication
            app?.incomingCallCoordinator?.onCallRingingDetected(
                source = "screening_service",
                rawPhoneNumber = number,
                fallbackDisplayName = callerDisplay
            )
        }

        // Always allow call through normally so JARVIS can announce and follow voice instructions
        respondToCall(callDetails, CallResponse.Builder().build())
    }
}
