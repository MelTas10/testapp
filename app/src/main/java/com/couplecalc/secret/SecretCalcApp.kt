package com.couplecalc.secret

import android.app.Application
import com.google.firebase.FirebaseApp

class SecretCalcApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
    }
}
