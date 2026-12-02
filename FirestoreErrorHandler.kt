package com.example.data.firebase

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONObject
import kotlin.coroutines.cancellation.CancellationException

enum class OperationType(val wireName: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

object FirestoreErrorHandler {
    private const val TAG = "FirestoreError"

    fun logAndFormat(
        error: Throwable,
        operationType: OperationType,
        path: String?,
        auth: FirebaseAuth = FirebaseAuth.getInstance(),
    ): String {
        if (error is CancellationException) throw error

        val currentUser = auth.currentUser
        val code = (error as? FirebaseFirestoreException)?.code?.name ?: "UNKNOWN"

        val payload = JSONObject().apply {
            put("error", error.message ?: error.toString())
            put("code", code)
            put("operationType", operationType.wireName)
            put("path", path ?: "")
            put(
                "authInfo",
                JSONObject().apply {
                    put("userId", currentUser?.uid ?: JSONObject.NULL)
                    put("email", currentUser?.email ?: JSONObject.NULL)
                    put("emailVerified", currentUser?.isEmailVerified ?: false)
                }
            )
        }
        Log.e(TAG, "Firestore Error: $payload", error)

        return when ((error as? FirebaseFirestoreException)?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "ડેટા એક્સેસ કરવાની પરવાનગી નથી. કૃપા કરીને એકાઉન્ટ અથવા ઇન્ટરનેટ ચકાસો."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "સર્વર સાથે કનેક્શન મળી શક્યું નથી. કૃપા કરીને થોડીવાર પછી ફરી પ્રયાસ કરો."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "સેશન સમાપ્ત થઈ ગયું છે. કૃપા કરીને ફરી લૉગિન કરો."
            else -> error.localizedMessage ?: "ડેટા સેવ અથવા લોડ કરવામાં મુશ્કેલી આવી."
        }
    }
}
