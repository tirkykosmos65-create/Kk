package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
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
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun extractFirestoreRootError(error: Throwable): Throwable? {
    val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError == null && error is CancellationException) return null
    return firestoreError ?: error
}

fun friendlyFirestoreMessage(error: Throwable, fallback: String = "Operation failed"): String {
    val root = extractFirestoreRootError(error) ?: return fallback
    val msg = root.message.orEmpty()
    return when {
        msg.contains("Quota exceeded", ignoreCase = true) ->
            "Firestore daily quota exceeded. Quota resets tomorrow."
        msg.contains("PERMISSION_DENIED", ignoreCase = true) ->
            "Permission denied by security rules. Verify your account role and gym approval status."
        msg.contains("UNAVAILABLE", ignoreCase = true) ->
            "Network unavailable. Please check your connection and try again."
        msg.isNotBlank() -> msg
        else -> fallback
    }
}

fun <T> Flow<T>.toUiStateFlow(
    operationType: OperationType,
    path: String,
    activeUid: String
): Flow<UiState<T>> = this
    .map<T, UiState<T>> { UiState.Success(it) }
    .catch { error ->
        val root = extractFirestoreRootError(error)
        if (root == null) throw error
        if (FirebaseAuth.getInstance().currentUser?.uid == activeUid) {
            handleFirestoreError(root, operationType, path)
        }
        emit(UiState.Error(friendlyFirestoreMessage(root, "Failed to load data")))
    }
