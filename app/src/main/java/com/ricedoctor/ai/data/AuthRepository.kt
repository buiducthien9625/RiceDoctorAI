package com.ricedoctor.ai.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.ricedoctor.ai.model.UserProfile
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.Locale

data class ParsedContact(
    val authEmail: String,
    val email: String,
    val phone: String,
    val isPhone: Boolean
)

object AccountInputHelper {
    private val usernameRegex = Regex("^[a-z0-9._]{3,24}$")
    private val emailRegex = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val phoneRegex = Regex("^(0|\\+84|84)[0-9]{8,10}$")

    fun normalizeUsername(raw: String): String = raw.trim().lowercase(Locale.ROOT)

    fun validateUsername(raw: String): String {
        val clean = normalizeUsername(raw)
        require(usernameRegex.matches(clean)) {
            "Tên đăng nhập gồm 3–24 ký tự (chữ thường, số, dấu chấm hoặc gạch dưới, không dấu cách)."
        }
        return clean
    }

    fun normalizePhone(raw: String): String {
        val compact = raw.trim().replace(" ", "").replace("-", "").replace(".", "")
        return when {
            compact.startsWith("+84") -> "0" + compact.removePrefix("+84")
            compact.startsWith("84") && compact.length >= 10 -> "0" + compact.removePrefix("84")
            else -> compact
        }
    }

    fun isPhoneNumber(raw: String): Boolean {
        val compact = raw.trim().replace(" ", "").replace("-", "").replace(".", "")
        return phoneRegex.matches(compact)
    }

    fun isEmail(raw: String): Boolean = emailRegex.matches(raw.trim())

    fun parseContact(raw: String): ParsedContact {
        val trimmed = raw.trim()
        return when {
            isEmail(trimmed) -> ParsedContact(
                authEmail = trimmed.lowercase(Locale.ROOT),
                email = trimmed.lowercase(Locale.ROOT),
                phone = "",
                isPhone = false
            )
            isPhoneNumber(trimmed) -> {
                val phone = normalizePhone(trimmed)
                ParsedContact(
                    authEmail = "phone_$phone@ricedoctor.local",
                    email = "",
                    phone = phone,
                    isPhone = true
                )
            }
            else -> throw IllegalArgumentException("Nhập đúng Số điện thoại (VD: 0912345678) hoặc Gmail hợp lệ.")
        }
    }
}

class AuthRepository(private val context: Context) {

    fun isFirebaseConfigured(): Boolean {
        if (FirebaseApp.getApps(context).isNotEmpty()) return true
        return runCatching { FirebaseApp.initializeApp(context) != null }.getOrDefault(false)
    }

    fun resolveGoogleWebClientId(): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return context.getString(resId).takeIf { it.isNotBlank() }
    }

    fun localAvatarPath(uid: String): String? {
        val file = File(File(context.filesDir, "avatars"), "$uid.jpg")
        return file.absolutePath.takeIf { file.exists() }
    }

    fun clearLocalAvatar(uid: String) {
        runCatching { File(File(context.filesDir, "avatars"), "$uid.jpg").delete() }
    }

    fun saveLocalAvatar(uid: String, uri: android.net.Uri): String {
        val dir = File(context.filesDir, "avatars").apply { mkdirs() }
        val target = File(dir, "$uid.jpg")
        val bitmap = com.ricedoctor.ai.ai.ImagePreprocessor.decode(context, uri)
        try {
            val scale = minOf(1f, 360f / maxOf(bitmap.width, bitmap.height))
            val resized = android.graphics.Bitmap.createScaledBitmap(
                bitmap,
                maxOf(1, (bitmap.width * scale).toInt()),
                maxOf(1, (bitmap.height * scale).toInt()),
                true
            )
            try {
                target.outputStream().use { out ->
                    check(resized.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, out))
                }
            } finally {
                if (resized !== bitmap) resized.recycle()
            }
        } finally {
            bitmap.recycle()
        }
        return target.absolutePath
    }

    fun currentUser(): UserProfile? {
        if (!isFirebaseConfigured()) return null
        val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() ?: return null
        return user.toProfile()
    }

    suspend fun loadFullProfile(): UserProfile? {
        val base = currentUser() ?: return null
        val localAvatar = localAvatarPath(base.uid)
        return runCatching {
            val doc = FirebaseFirestore.getInstance()
                .collection("users")
                .document(base.uid)
                .get()
                .await()
            if (doc.exists()) {
                val cloudPhoto = doc.getString("photoUrl")?.takeIf { it.isNotBlank() }
                base.copy(
                    displayName = doc.getString("displayName")?.takeIf { it.isNotBlank() } ?: base.displayName,
                    username = doc.getString("username").orEmpty(),
                    phone = doc.getString("phone").orEmpty(),
                    email = doc.getString("email")?.takeIf { it.isNotBlank() } ?: base.email,
                    photoUrl = localAvatar ?: base.photoUrl ?: cloudPhoto
                )
            } else {
                base.copy(photoUrl = localAvatar ?: base.photoUrl)
            }
        }.getOrDefault(base.copy(photoUrl = localAvatar ?: base.photoUrl))
    }

    suspend fun registerAccount(
        fullName: String,
        usernameRaw: String,
        contactRaw: String,
        password: String
    ): UserProfile {
        check(isFirebaseConfigured()) {
            "Chưa cấu hình Firebase. Hãy thêm tệp google-services.json vào thư mục app/."
        }
        val cleanName = fullName.trim()
        require(cleanName.length >= 2) { "Họ tên cần ít nhất 2 ký tự." }
        val username = AccountInputHelper.validateUsername(usernameRaw)
        val contact = AccountInputHelper.parseContact(contactRaw)
        require(password.length >= 6) { "Mật khẩu cần ít nhất 6 ký tự." }

        val db = FirebaseFirestore.getInstance()
        val lookupRef = db.collection("account_lookup").document("user_$username")
        val existingUsername = runCatching { lookupRef.get().await() }.getOrNull()
        if (existingUsername?.exists() == true) {
            throw IllegalArgumentException("Tên đăng nhập \"$username\" đã được sử dụng. Hãy chọn tên khác.")
        }

        val auth = FirebaseAuth.getInstance()
        val result = try {
            auth.createUserWithEmailAndPassword(contact.authEmail, password).await()
        } catch (e: FirebaseAuthUserCollisionException) {
            throw IllegalArgumentException(
                if (contact.isPhone) "Số điện thoại này đã được đăng ký."
                else "Email này đã được đăng ký."
            )
        } catch (e: FirebaseNetworkException) {
            throw IllegalStateException("Không có kết nối Internet. Vui lòng kiểm tra mạng.")
        }
        val user = requireNotNull(result.user) { "Không tạo được tài khoản." }

        runCatching {
            user.updateProfile(
                UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build()
            ).await()
            user.reload().await()
        }

        val profileData = mapOf(
            "uid" to user.uid,
            "displayName" to cleanName,
            "username" to username,
            "phone" to contact.phone,
            "email" to contact.email,
            "authEmail" to contact.authEmail,
            "provider" to if (contact.isPhone) "Số điện thoại" else "Gmail / Email",
            "createdAtMs" to System.currentTimeMillis()
        )
        runCatching {
            db.collection("users").document(user.uid).set(profileData).await()
            lookupRef.set(mapOf("authEmail" to contact.authEmail, "uid" to user.uid)).await()
            if (contact.isPhone) {
                db.collection("account_lookup")
                    .document("phone_${contact.phone}")
                    .set(mapOf("authEmail" to contact.authEmail, "uid" to user.uid))
                    .await()
            }
        }

        return (auth.currentUser ?: user).toProfile(username = username, phone = contact.phone, realEmail = contact.email)
    }

    suspend fun signInWithIdentifier(identifierRaw: String, password: String): UserProfile {
        check(isFirebaseConfigured()) {
            "Chưa cấu hình Firebase. Hãy thêm tệp google-services.json vào thư mục app/."
        }
        val identifier = identifierRaw.trim()
        require(identifier.isNotEmpty()) { "Vui lòng nhập Tên đăng nhập, Số điện thoại hoặc Gmail." }
        require(password.isNotEmpty()) { "Vui lòng nhập mật khẩu." }

        val authEmail = when {
            AccountInputHelper.isEmail(identifier) -> identifier.lowercase(Locale.ROOT)
            AccountInputHelper.isPhoneNumber(identifier) -> {
                val phone = AccountInputHelper.normalizePhone(identifier)
                "phone_$phone@ricedoctor.local"
            }
            else -> {
                val username = AccountInputHelper.normalizeUsername(identifier)
                val doc = FirebaseFirestore.getInstance()
                    .collection("account_lookup")
                    .document("user_$username")
                    .get()
                    .await()
                doc.getString("authEmail")
                    ?: throw IllegalArgumentException("Không tìm thấy tài khoản với tên đăng nhập \"$identifier\".")
            }
        }

        val result = try {
            FirebaseAuth.getInstance()
                .signInWithEmailAndPassword(authEmail, password)
                .await()
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            throw IllegalArgumentException("Sai thông tin đăng nhập hoặc mật khẩu.")
        } catch (e: FirebaseAuthInvalidUserException) {
            throw IllegalArgumentException("Tài khoản chưa được đăng ký.")
        } catch (e: FirebaseNetworkException) {
            throw IllegalStateException("Không có kết nối Internet. Vui lòng kiểm tra mạng.")
        }
        requireNotNull(result.user) { "Đăng nhập thất bại." }
        return loadFullProfile() ?: result.user!!.toProfile()
    }

    suspend fun sendPasswordReset(emailRaw: String) {
        check(isFirebaseConfigured()) {
            "Chưa cấu hình Firebase. Hãy thêm tệp google-services.json vào thư mục app/."
        }
        val cleanEmail = emailRaw.trim()
        require(AccountInputHelper.isEmail(cleanEmail)) {
            "Chức năng đặt lại mật khẩu qua email chỉ áp dụng cho tài khoản đăng ký bằng Gmail/Email."
        }
        FirebaseAuth.getInstance().sendPasswordResetEmail(cleanEmail).await()
    }

    suspend fun signInWithGoogleIdToken(idToken: String, googlePhotoUrl: String? = null): UserProfile {
        check(isFirebaseConfigured()) {
            "Chưa cấu hình Firebase. Hãy thêm tệp google-services.json vào thư mục app/."
        }
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val result = FirebaseAuth.getInstance().signInWithCredential(credential).await()
        val user = requireNotNull(result.user) { "Không lấy được thông tin tài khoản Google." }
        val latestGooglePhoto = googlePhotoUrl?.takeIf { it.isNotBlank() } ?: user.photoUrl?.toString()
        if (!latestGooglePhoto.isNullOrBlank()) {
            // Cập nhật avatar thành ảnh đại diện hiện tại của tài khoản Google
            clearLocalAvatar(user.uid)
            runCatching {
                FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(user.uid)
                    .set(
                        mapOf(
                            "uid" to user.uid,
                            "displayName" to (user.displayName ?: "Người dùng Google"),
                            "email" to (user.email ?: ""),
                            "photoUrl" to latestGooglePhoto,
                            "provider" to "Google",
                            "updatedAtMs" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
                    .await()
            }
        }
        val full = loadFullProfile() ?: user.toProfile()
        return full.copy(photoUrl = latestGooglePhoto ?: full.photoUrl)
    }

    fun signOut() {
        if (isFirebaseConfigured()) {
            runCatching { FirebaseAuth.getInstance().signOut() }
        }
    }

    private fun FirebaseUser.toProfile(
        username: String = "",
        phone: String = "",
        realEmail: String? = null
    ): UserProfile {
        val rawEmail = realEmail ?: email.orEmpty()
        val isInternalPhone = rawEmail.startsWith("phone_") && rawEmail.endsWith("@ricedoctor.local")
        val extractedPhone = phone.ifBlank {
            if (isInternalPhone) rawEmail.removePrefix("phone_").removeSuffix("@ricedoctor.local") else ""
        }
        val displayEmail = if (isInternalPhone) "" else rawEmail
        val providers = providerData.map { it.providerId }
        val providerLabel = when {
            "google.com" in providers -> "Google"
            extractedPhone.isNotEmpty() -> "Số điện thoại"
            "password" in providers -> "Gmail / Email"
            else -> "Firebase"
        }
        return UserProfile(
            uid = uid,
            displayName = displayName?.takeIf { it.isNotBlank() } ?: "Người dùng Rice Doctor",
            email = displayEmail,
            photoUrl = photoUrl?.toString(),
            provider = providerLabel,
            username = username,
            phone = extractedPhone
        )
    }
}
