// ProfileActivity - Activity allowing users to review and edit profile details.
// Created by Siyabonga Popela. Edited by Thanyani Nemukumbini.
// Date: 2025-09-16
package com.asylo.nexa.feature.identity

import com.asylo.nexa.di.AppModule
import com.asylo.nexa.core.domain.model.ProfileUpdateResult
import com.asylo.nexa.core.domain.model.PasswordChangeResult
import com.asylo.nexa.NexaApp
import com.asylo.nexa.core.domain.model.UserEntity
import com.asylo.nexa.feature.onboarding.LoginActivity
import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.provider.MediaStore
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.asylo.nexa.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import de.hdodenhof.circleimageview.CircleImageView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ProfileActivity : AppCompatActivity() {

    private lateinit var profileImage: CircleImageView
    private lateinit var etUsername: TextInputEditText
    private lateinit var etFirstName: TextInputEditText
    private lateinit var etLastName: TextInputEditText
    private lateinit var etCurrentPassword: TextInputEditText
    private lateinit var etNewPassword: TextInputEditText
    private lateinit var etConfirmPassword: TextInputEditText
    private lateinit var btnSave: MaterialButton
    private lateinit var btnChangePassword: MaterialButton
    private lateinit var btnLogout: MaterialButton
    private lateinit var btnBack: ImageView

    private var selectedImageUri: Uri? = null
    private var currentUser: UserEntity? = null
    private var currentProfileImage: ByteArray? = null

    private val accountRepository = AppModule.accountRepository
    private val peerRepository = AppModule.peerRepository
    private val messageRepository = AppModule.messageRepository
    private val sessionManager = AppModule.settingsRepository

    private val galleryLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                selectedImageUri = uri
                profileImage.setImageURI(uri)
            }
        }
    }

    // onCreate: prepares layout, loads profile data, and sets up UI interactions.

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)
        initViews()
        setupClickListeners()
        loadProfileData()
    }

    private fun initViews() {
        profileImage = findViewById(R.id.profileImage)
        etUsername = findViewById(R.id.etUsername)
        etFirstName = findViewById(R.id.etFirstName)
        etLastName = findViewById(R.id.etLastName)
        etCurrentPassword = findViewById(R.id.etCurrentPassword)
        etNewPassword = findViewById(R.id.etNewPassword)
        etConfirmPassword = findViewById(R.id.etConfirmPassword)
        btnSave = findViewById(R.id.btnSave)
        btnChangePassword = findViewById(R.id.btnChangePassword)
        btnLogout = findViewById(R.id.btnLogout)
        btnBack = findViewById(R.id.btnBack)
    }

    private fun setupClickListeners() {
        profileImage.setOnClickListener { openGallery() }
        btnSave.setOnClickListener { saveProfile() }
        btnChangePassword.setOnClickListener { changePassword() }
        btnLogout.setOnClickListener { performLogout() }
        btnBack.setOnClickListener { finish() }
    }

    private fun openGallery() {
        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        galleryLauncher.launch(intent)
    }

    private fun loadProfileData() {
        lifecycleScope.launch {
            // Thanyani: fetch from Room asynchronously so toolbar animations stay smooth.
            val user = accountRepository.getCurrentUser()
            if (user == null) {
                Toast.makeText(this@ProfileActivity, getString(R.string.profile_not_logged_in), Toast.LENGTH_SHORT).show()
                finish()
                return@launch
            }
            currentUser = user
            etUsername.setText(user.username)

            val (firstName, lastName) = parseDeviceInfo(user.deviceInfo)
            etFirstName.setText(firstName ?: "")
            etLastName.setText(lastName ?: "")

            user.profilePicture?.let { bytes ->
                currentProfileImage = bytes
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                profileImage.setImageBitmap(bitmap)
            }

            clearPasswordFields()
        }
    }

    private fun parseDeviceInfo(deviceInfo: String?): Pair<String?, String?> {
        if (deviceInfo.isNullOrBlank()) return null to null
        return try {
            val json = JSONObject(deviceInfo)
            json.optString("firstName").takeIf { it.isNotBlank() } to
                json.optString("lastName").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null to null
        }
    }

    private fun saveProfile() {
        val username = etUsername.text?.toString()?.trim().orEmpty()
        val firstName = etFirstName.text?.toString()?.trim().orEmpty()
        val lastName = etLastName.text?.toString()?.trim().orEmpty()

        if (username.isEmpty()) {
            Toast.makeText(this, getString(R.string.profile_invalid_input), Toast.LENGTH_SHORT).show()
            return
        }

        lifecycleScope.launch {
            // Thanyani: fetch from Room asynchronously so toolbar animations stay smooth.
            val imageBytes = selectedImageUri?.let { readBytesFromUri(it) } ?: currentProfileImage
            when (val result = accountRepository.updateCurrentUserProfile(
                username = username,
                firstName = firstName.takeIf { it.isNotEmpty() },
                lastName = lastName.takeIf { it.isNotEmpty() },
                profilePicture = imageBytes
            )) {
                is ProfileUpdateResult.Success -> {
                    currentUser = result.user
                    currentProfileImage = result.user.profilePicture
                    selectedImageUri = null
                    AppModule.networkingRepository.refreshLocalDisplayName()
                    Toast.makeText(this@ProfileActivity, getString(R.string.profile_updated_success), Toast.LENGTH_SHORT).show()
                }
                ProfileUpdateResult.UsernameTaken -> {
                    etUsername.error = getString(R.string.profile_username_taken)
                }
                ProfileUpdateResult.InvalidInput -> {
                    Toast.makeText(this@ProfileActivity, getString(R.string.profile_invalid_input), Toast.LENGTH_SHORT).show()
                }
                ProfileUpdateResult.NotLoggedIn -> {
                    Toast.makeText(this@ProfileActivity, getString(R.string.profile_not_logged_in), Toast.LENGTH_SHORT).show()
                    finish()
                }
                ProfileUpdateResult.Failure -> {
                    Toast.makeText(this@ProfileActivity, getString(R.string.profile_update_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun changePassword() {
        val currentPassword = etCurrentPassword.text?.toString()?.trim().orEmpty()
        val newPassword = etNewPassword.text?.toString()?.trim().orEmpty()
        val confirmPassword = etConfirmPassword.text?.toString()?.trim().orEmpty()

        if (currentPassword.isEmpty() || newPassword.isEmpty() || confirmPassword.isEmpty()) {
            Toast.makeText(this, getString(R.string.password_fields_required), Toast.LENGTH_SHORT).show()
            return
        }

        if (newPassword != confirmPassword) {
            Toast.makeText(this, getString(R.string.passwords_do_not_match), Toast.LENGTH_SHORT).show()
            return
        }

        lifecycleScope.launch {
            // Thanyani: fetch from Room asynchronously so toolbar animations stay smooth.
            when (accountRepository.changeCurrentUserPassword(currentPassword, newPassword)) {
                PasswordChangeResult.Success -> {
                    Toast.makeText(this@ProfileActivity, getString(R.string.password_changed_success), Toast.LENGTH_SHORT).show()
                    clearPasswordFields()
                }
                PasswordChangeResult.IncorrectPassword -> {
                    Toast.makeText(this@ProfileActivity, getString(R.string.password_incorrect), Toast.LENGTH_SHORT).show()
                }
                PasswordChangeResult.TooShort -> {
                    Toast.makeText(this@ProfileActivity, getString(R.string.password_too_short), Toast.LENGTH_SHORT).show()
                }
                PasswordChangeResult.NotLoggedIn -> {
                    Toast.makeText(this@ProfileActivity, getString(R.string.profile_not_logged_in), Toast.LENGTH_SHORT).show()
                    finish()
                }
                PasswordChangeResult.Failure -> {
                    Toast.makeText(this@ProfileActivity, getString(R.string.password_change_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun clearPasswordFields() {
        etCurrentPassword.setText("")
        etNewPassword.setText("")
        etConfirmPassword.setText("")
    }

    private suspend fun readBytesFromUri(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }

    private fun performLogout() {
        lifecycleScope.launch {
            // Thanyani: fetch from Room asynchronously so toolbar animations stay smooth.
            val ownerId = NexaApp.getInstance().getActiveUserId()
            val localDeviceId = NexaApp.currentDeviceID
            if (!ownerId.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        messageRepository.cleanupConversationCache(ownerId, localDeviceId)
                        peerRepository.cleanupOldPeers(ownerId)
                    }.onFailure { Log.w(TAG, "Failed to prune cached data", it) }
                }
            }

            accountRepository.logoutCurrentUser()
            sessionManager.clearSession()
            sessionManager.setActiveUserId(null)

            val nexa = NexaApp.getInstance()
            nexa.setActiveUserId(null)

            runCatching {
                nexa.stopNearbyServices()
                AppModule.networkingRepository.shutdown()
            }.onFailure { Log.w(TAG, "Failed to stop Nearby services", it) }
            runCatching { NexaApp.getInstance().stopDtnMessageManager() }
                .onFailure { Log.w(TAG, "Failed to stop DTN manager", it) }

            withContext(Dispatchers.IO) {
                runCatching { AppModule.identityRepository.clearKeyCache() }
                    .onFailure { Log.w(TAG, "Failed to clear key cache", it) }
            }

            val intent = Intent(this@ProfileActivity, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }
    }

    companion object {
        private const val TAG = "ProfileScreen"
    }
}




