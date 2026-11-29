// SignUpActivity - Activity guiding new user registration and onboarding.
// Created by Siyabonga Popela. Edited by Thanyani Nemukumbini.
// Date: 2025-08-28
package com.asylo.nexa.feature.onboarding

import com.asylo.nexa.di.AppModule
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.NexaApp
import com.asylo.nexa.core.navigation.finishWithAnimation
import com.asylo.nexa.core.navigation.startActivityWithAnimation
import com.asylo.nexa.feature.conversations.ChatsActivity
import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.asylo.nexa.R
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class SignUpActivity : AppCompatActivity() {

    private lateinit var etUsername: EditText
    private lateinit var etPassword: EditText
    private lateinit var etConfirmPassword: EditText
    private lateinit var btnSignUp: MaterialButton
    private lateinit var tvLogin: TextView

    private val accountRepository = AppModule.accountRepository
    private val sessionManager = AppModule.settingsRepository

    // onCreate: sets up layout, binds views, and attaches interaction handlers.

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up)
        initViews()
        setupClickListeners()
        setupBackNavigation()
    }

    private fun initViews() {
        etUsername = findViewById(R.id.etUsername)
        etPassword = findViewById(R.id.etPassword)
        etConfirmPassword = findViewById(R.id.etConfirmPassword)
        btnSignUp = findViewById(R.id.btnSignUp)
        tvLogin = findViewById(R.id.tvLogin)
    }

    private fun setupClickListeners() {
        btnSignUp.setOnClickListener { attemptSignUp() }
        tvLogin.setOnClickListener { navigateToLogin() }
    }

    private fun attemptSignUp() {
        val username = etUsername.text.toString().trim()
        val password = etPassword.text.toString()
        val confirmPassword = etConfirmPassword.text.toString()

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

        if (confirmPassword.isEmpty()) {
            etConfirmPassword.error = "Please confirm your password"
            return
        }

        if (password != confirmPassword) {
            etConfirmPassword.error = "Passwords do not match"
            return
        }

        createAccount(username, password)
    }

    private fun createAccount(username: String, password: String) {
        lifecycleScope.launch {
            // Thanyani: wrap repository call so Room writes happen off the main thread.
            setLoading(true)
            when (val result = accountRepository.registerUser(username, password)) {
                is RegistrationResult.Success -> {
                    try {
                        AppModule.identityRepository.initializeDeviceKeys()
                    } catch (_: Exception) {
                        // Key initialization will be retried the next time services start.
                    }
                    NexaApp.getInstance().setActiveUserId(result.user.id)
                    sessionManager.setActiveUserId(result.user.id)

                    Toast.makeText(
                        this@SignUpActivity,
                        "Account created successfully!",
                        Toast.LENGTH_SHORT
                    ).show()
                    sessionManager.setRememberMeEnabled(true)
                    sessionManager.rememberUser(result.user.id)
                    navigateToChats()
                }
                RegistrationResult.UsernameTaken -> {
                    etUsername.error = "That username is already taken"
                }
                RegistrationResult.InvalidInput -> {
                    Toast.makeText(
                        this@SignUpActivity,
                        "Please enter a valid username",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                RegistrationResult.Failure -> {
                    Toast.makeText(
                        this@SignUpActivity,
                        "Unable to create account. Please try again",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            setLoading(false)
        }
    }

    private fun setLoading(isLoading: Boolean) {
        btnSignUp.isEnabled = !isLoading
        btnSignUp.text = if (isLoading) getString(R.string.creating_account) else getString(R.string.sign_up_button)
    }

    private fun navigateToChats() {
        val intent = Intent(this, ChatsActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivityWithAnimation(intent, R.anim.slide_in_right, R.anim.slide_out_left)
        finish()
    }

    private fun navigateToLogin() {
        val intent = Intent(this, LoginActivity::class.java)
        startActivityWithAnimation(intent, R.anim.slide_in_left, R.anim.slide_out_right)
        finish()
    }

    // Back navigation: closes the screen with a slide transition.

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this) {
            finishWithAnimation(R.anim.slide_in_left, R.anim.slide_out_right)
        }
    }
}






