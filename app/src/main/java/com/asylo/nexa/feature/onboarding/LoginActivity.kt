// LoginActivity - Activity handling user authentication and session bootstrap.
// Created by Siyabonga Popela. Edited by Thanyani Nemukumbini.
// Date: 2025-08-27
package com.asylo.nexa.feature.onboarding

import com.asylo.nexa.di.AppModule
import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.navigation.startActivityWithAnimation
import com.asylo.nexa.core.permissions.PermissionUtils
import com.asylo.nexa.feature.conversations.ChatsActivity
import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.asylo.nexa.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var etUsername: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnLogin: MaterialButton
    private lateinit var tvSignUp: TextView
    private lateinit var tvForgotPassword: TextView
    private lateinit var chkRememberMe: MaterialCheckBox

    private val sessionRepository = AppModule.sessionRepository
    private val sessionManager = AppModule.settingsRepository
    private val requestAllPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val deniedPermissions = results.filterValues { !it }.keys
            if (deniedPermissions.isNotEmpty()) {
                Toast.makeText(
                    this,
                    getString(R.string.permissions_denied_warning),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    private var autoLoginAttempted = false

    // onCreate: inflates layout, binds views, wires listeners, and checks permissions.

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        initViews()
        setupClickListeners()
        ensureRuntimePermissions()
    }

    // onStart: attempts auto-login if remember-me is enabled and user exists.

    override fun onStart() {
        super.onStart()
        maybeAutoLogin()
        // Thanyani: auto-login is opt-in; short-circuit to avoid repeated DB hits.
    }

    private fun initViews() {
        etUsername = findViewById(R.id.etUsername)
        etPassword = findViewById(R.id.etPassword)
        btnLogin = findViewById(R.id.btnLogin)
        tvSignUp = findViewById(R.id.tvSignUp)
        tvForgotPassword = findViewById(R.id.tvForgotPassword)
        chkRememberMe = findViewById(R.id.chkRememberMe)

        chkRememberMe.isChecked = sessionManager.isRememberMeEnabled()
    }

    private fun setupClickListeners() {
        btnLogin.setOnClickListener { attemptLogin() }
        tvSignUp.setOnClickListener { navigateToSignUp() }
        tvForgotPassword.setOnClickListener { showForgotPasswordDialog() }

    }

    private fun ensureRuntimePermissions() {
        val missingPermissions = PermissionUtils.getAllMissingPermissions(this)
        if (missingPermissions.isNotEmpty()) {
            requestAllPermissionsLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    private fun maybeAutoLogin() {
        if (autoLoginAttempted) {
            return
        }
        autoLoginAttempted = true
        lifecycleScope.launch {
            // SessionController checks the remembered id against the DB (F17) and switches the owner.
            if (sessionRepository.restore() is SessionState.SignedIn) {
                navigateToChatsScreen()
            }
        }
    }

    private fun attemptLogin() {
        val username = etUsername.text.toString().trim()
        val password = etPassword.text.toString()

        if (username.isEmpty()) {
            etUsername.error = "Username is required"
            return
        }

        if (password.isEmpty()) {
            etPassword.error = "Password is required"
            return
        }

        if (password.length < 6) {
            etPassword.error = "Password must be at least 6 characters"
            return
        }

        performLogin(username, password)
    }

    private fun performLogin(username: String, password: String) {
        lifecycleScope.launch {
            setLoading(true)
            // Remember-me is persisted by SessionController only after the credentials were accepted.
            when (sessionRepository.signIn(username, password, chkRememberMe.isChecked)) {
                is AuthenticationResult.Success -> navigateToChatsScreen()
                AuthenticationResult.UserNotFound -> {
                    Toast.makeText(this@LoginActivity, "Account not found", Toast.LENGTH_SHORT).show()
                }
                AuthenticationResult.InvalidCredentials -> {
                    Toast.makeText(this@LoginActivity, "Invalid credentials", Toast.LENGTH_SHORT).show()
                }
            }
            setLoading(false)
        }
    }

    private fun setLoading(isLoading: Boolean) {
        btnLogin.isEnabled = !isLoading
        btnLogin.text = if (isLoading) getString(R.string.logging_in) else getString(R.string.login_button)
    }

    private fun navigateToChatsScreen() {
        val intent = Intent(this, ChatsActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivityWithAnimation(intent, R.anim.slide_in_right, R.anim.slide_out_left)
        finish()
    }

    private fun navigateToSignUp() {
        val intent = Intent(this, SignUpActivity::class.java)
        startActivityWithAnimation(intent, R.anim.slide_in_right, R.anim.slide_out_left)
    }

    private fun showForgotPasswordDialog() {
        Toast.makeText(this, "Forgot password feature coming soon", Toast.LENGTH_SHORT).show()
    }
}







