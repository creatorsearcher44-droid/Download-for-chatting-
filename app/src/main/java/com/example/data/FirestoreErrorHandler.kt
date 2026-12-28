package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
    auth: FirebaseAuth? = null,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val code = (rootError as? FirebaseFirestoreException)?.code?.name ?: rootError.javaClass.simpleName

    val resolvedAuth = auth ?: try {
        FirebaseAuth.getInstance()
    } catch (_: Exception) {
        null
    }
    val currentUser = try {
        resolvedAuth?.currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("appName", resolvedAuth?.app?.name)
        put("emailVerified", currentUser?.isEmailVerified)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("code", code)
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error [$code ${operationType.value.uppercase()} $path]: $jsonString")
    return jsonString
}

fun friendlyFirestoreMessage(
    error: Throwable,
    isDirectSend: Boolean = false,
    operation: OperationType? = null,
    path: String? = null,
): String {
    val firestoreException = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    val base = when (firestoreException?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            if (isDirectSend) {
                "Message not sent. You may not have permission or this contact may be blocked."
            } else {
                "You don't have permission for this action."
            }
        FirebaseFirestoreException.Code.UNAVAILABLE ->
            "You're offline. Please check your connection and try again."
        FirebaseFirestoreException.Code.NOT_FOUND ->
            "The requested record could not be found."
        FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
            "Daily database quota reached. Please try again later."
        else -> error.localizedMessage ?: "Something went wrong. Please try again."
    }
    return if (firestoreException?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED &&
        operation != null && !path.isNullOrBlank()
    ) {
        "$base (${operation.value.uppercase()} $path)"
    } else {
        base
    }
}
