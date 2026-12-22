package com.ricedoctor.ai.ui

import android.app.Activity
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.ricedoctor.ai.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Suppress("DEPRECATION")
class LoginFragment : PageFragment() {
    private var busy = false
    private var registerMode = false
    private var statusView: TextView? = null

    private val googleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            busy = false
            statusView?.text = "Bạn đã hủy đăng nhập Google."
            statusView?.setTextColor(color(R.color.muted))
            return@registerForActivityResult
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val account = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                    .getResult(ApiException::class.java)
                val idToken = requireNotNull(account.idToken) {
                    "Không nhận được Google ID Token. Hãy kiểm tra lại SHA-1 trong Firebase Console."
                }
                val googlePhoto = account.photoUrl?.toString()
                val profile = withContext(Dispatchers.IO) {
                    vm.auth.signInWithGoogleIdToken(idToken, googlePhoto)
                }
                vm.onUserSignedIn(profile)
                vm.settings.onboarding = true
                notice("Xin chào ${profile.displayName}!")
                home()
            } catch (e: ApiException) {
                val detail = when (e.statusCode) {
                    10 -> "Lỗi cấu hình SHA-1 (Mã 10). Hãy kiểm tra lại mã SHA-1 và file google-services.json."
                    CommonStatusCodes.NETWORK_ERROR -> "Không có kết nối Internet."
                    CommonStatusCodes.CANCELED -> "Bạn đã hủy đăng nhập Google."
                    else -> "Mã lỗi Google Sign-In: ${e.statusCode} (${e.localizedMessage ?: "Không xác định"})."
                }
                statusView?.text = detail
                statusView?.setTextColor(color(R.color.danger))
                if (e.statusCode != CommonStatusCodes.CANCELED) {
                    showError("Đăng nhập Google thất bại", detail)
                }
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Đăng nhập Google thất bại."
                statusView?.text = msg
                statusView?.setTextColor(color(R.color.danger))
                showError("Đăng nhập Google thất bại", msg)
            } finally {
                busy = false
            }
        }
    }

    override fun render() {
        body.removeAllViews()
        val logo = ImageView(requireContext()).apply {
            setImageResource(R.drawable.ic_leaf)
            contentDescription = "Rice Doctor AI"
        }
        body.addView(
            logo,
            LinearLayout.LayoutParams(dp(60), dp(60)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(20)
                bottomMargin = dp(10)
            }
        )

        text(body, "Rice Doctor AI", 24f, true, color(R.color.primary)).gravity = Gravity.CENTER
        text(
            body,
            "Đăng ký hoặc đăng nhập để đồng bộ lịch sử Cloud, xem Dashboard thống kê và nhận cảnh báo bệnh theo thời tiết.",
            14f,
            tint = color(R.color.muted)
        ).gravity = Gravity.CENTER

        val status = text(body, "", 14f, tint = color(R.color.muted))
        status.gravity = Gravity.CENTER
        statusView = status

        val formCard = card()
        val tabs = TabLayout(requireContext()).apply {
            addTab(newTab().setText("Đăng nhập"))
            addTab(newTab().setText("Đăng ký"))
            selectTab(getTabAt(if (registerMode) 1 else 0))
        }
        formCard.addView(tabs, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        val formContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
        }
        formCard.addView(formContainer, LinearLayout.LayoutParams(-1, -2))

        fun passwordInput(parent: LinearLayout, hint: String): EditText =
            input(parent, hint).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }

        fun renderForm() {
            formContainer.removeAllViews()
            if (registerMode) {
                val fullNameBox = input(formContainer, "Họ và Tên (VD: Bùi Đức Thiện)")
                val usernameBox = input(formContainer, "Tên đăng nhập (VD: ducthien)")
                val contactBox = input(formContainer, "Số điện thoại / Gmail")
                val passBox = passwordInput(formContainer, "Mật khẩu (tối thiểu 6 ký tự)")
                val confirmBox = passwordInput(formContainer, "Nhập lại mật khẩu")
                button(formContainer, "Đăng ký tài khoản") {
                    if (busy) return@button
                    val pass = passBox.text.toString()
                    val confirm = confirmBox.text.toString()
                    if (pass != confirm) {
                        status.text = "Mật khẩu nhập lại chưa khớp."
                        status.setTextColor(color(R.color.danger))
                        showError("Đăng ký thất bại", "Mật khẩu nhập lại chưa khớp.")
                        return@button
                    }
                    startRegister(
                        fullNameBox.text.toString(),
                        usernameBox.text.toString(),
                        contactBox.text.toString(),
                        pass,
                        status
                    )
                }
            } else {
                val identifierBox = input(formContainer, "Tên đăng nhập, Số ĐT hoặc Gmail")
                val passBox = passwordInput(formContainer, "Mật khẩu")
                button(formContainer, "Đăng nhập") {
                    if (busy) return@button
                    startSignIn(identifierBox.text.toString(), passBox.text.toString(), status)
                }
                button(formContainer, "Quên mật khẩu?", true) {
                    if (busy) return@button
                    startPasswordReset(identifierBox.text.toString(), status)
                }
            }
        }

        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                registerMode = tab.position == 1
                status.text = ""
                renderForm()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        renderForm()

        val socialCard = card()
        text(socialCard, "Hoặc tiếp tục nhanh bằng", 15f, true).gravity = Gravity.CENTER

        button(socialCard, "Đăng nhập bằng Google") {
            if (busy) return@button
            startGoogleLogin(status)
        }

        val guestCard = card()
        text(guestCard, "Dùng nhanh không cần tài khoản", 16f, true)
        text(
            guestCard,
            "Chế độ Khách cho phép quét bệnh AI offline, tra cứu kiến thức, máy tính diện tích và lưu lịch sử cục bộ trên máy (dữ liệu sẽ mất khi xóa ứng dụng).",
            13f,
            tint = color(R.color.muted)
        )
        button(guestCard, "Tiếp tục với chế độ Khách", true) {
            vm.settings.onboarding = true
            home()
        }
    }

    private fun startRegister(
        fullName: String,
        username: String,
        contact: String,
        password: String,
        status: TextView
    ) {
        busy = true
        status.text = "Đang tạo tài khoản..."
        status.setTextColor(color(R.color.muted))
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val profile = withContext(Dispatchers.IO) {
                    vm.auth.registerAccount(fullName, username, contact, password)
                }
                vm.onUserSignedIn(profile)
                vm.settings.onboarding = true
                notice("Đăng ký thành công! Xin chào ${profile.displayName}.")
                home()
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Vui lòng kiểm tra thông tin."
                status.text = "Đăng ký thất bại: $msg"
                status.setTextColor(color(R.color.danger))
                showError("Đăng ký thất bại", msg)
            } finally {
                busy = false
            }
        }
    }

    private fun startSignIn(identifier: String, password: String, status: TextView) {
        busy = true
        status.text = "Đang đăng nhập..."
        status.setTextColor(color(R.color.muted))
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val profile = withContext(Dispatchers.IO) {
                    vm.auth.signInWithIdentifier(identifier, password)
                }
                vm.onUserSignedIn(profile)
                vm.settings.onboarding = true
                notice("Xin chào ${profile.displayName}!")
                home()
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Sai thông tin đăng nhập hoặc mật khẩu."
                status.text = "Đăng nhập thất bại: $msg"
                status.setTextColor(color(R.color.danger))
                showError("Đăng nhập thất bại", msg)
            } finally {
                busy = false
            }
        }
    }

    private fun startPasswordReset(email: String, status: TextView) {
        busy = true
        status.text = "Đang gửi email đặt lại mật khẩu..."
        status.setTextColor(color(R.color.muted))
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { vm.auth.sendPasswordReset(email) }
                status.text = "Đã gửi liên kết đặt lại mật khẩu tới email của bạn."
                status.setTextColor(color(R.color.primary))
                notice("Đã gửi email đặt lại mật khẩu.")
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Không gửi được email đặt lại mật khẩu."
                status.text = msg
                status.setTextColor(color(R.color.danger))
                showError("Không gửi được email", msg)
            } finally {
                busy = false
            }
        }
    }

    private fun startGoogleLogin(status: TextView) {
        if (!vm.auth.isFirebaseConfigured()) {
            val msg = "Chưa có tệp google-services.json trong thư mục app/. Hãy hoàn tất cấu hình Firebase."
            status.text = msg
            status.setTextColor(color(R.color.warning))
            showError("Chưa cấu hình Firebase", msg)
            return
        }
        val webClientId = vm.auth.resolveGoogleWebClientId()
        if (webClientId == null) {
            val msg = "Chưa tìm thấy default_web_client_id. Hãy bật Google Sign-In trong Firebase Console và tải lại google-services.json."
            status.text = msg
            status.setTextColor(color(R.color.warning))
            showError("Thiếu cấu hình Google Sign-In", msg)
            return
        }

        busy = true
        status.text = "Đang mở chọn tài khoản Google..."
        status.setTextColor(color(R.color.muted))

        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(webClientId)
            .requestEmail()
            .requestProfile()
            .build()
        val client = GoogleSignIn.getClient(requireActivity(), gso)
        client.signOut().addOnCompleteListener {
            if (!isAdded) {
                busy = false
                return@addOnCompleteListener
            }
            googleLauncher.launch(client.signInIntent)
        }
    }

    private fun showError(title: String, message: String) {
        if (!isAdded) return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Đóng", null)
            .show()
    }
}
