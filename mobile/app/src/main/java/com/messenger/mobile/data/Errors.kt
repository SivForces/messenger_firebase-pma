package com.messenger.mobile.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException

fun Throwable.toUserMessage(): String = when (this) {
    is FirebaseAuthWeakPasswordException -> "Password should contain at least 6 characters"
    is FirebaseAuthUserCollisionException -> "Username name is already taken"
    is FirebaseAuthInvalidCredentialsException,
    is FirebaseAuthInvalidUserException -> "Wrong username or password"
    is FirebaseNetworkException -> "No connection to the server"
    is FirebaseFirestoreException -> "Database error (${code})"
    is IllegalArgumentException -> message ?: "Wrong data"
    else -> "Something went wrond"
}