package com.ricedoctor.ai.ui

import android.os.Bundle
import android.view.Gravity
import android.view.MenuItem
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import coil.load
import coil.transform.CircleCropTransformation
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.ricedoctor.ai.R
import com.ricedoctor.ai.data.SettingsRepository
import com.ricedoctor.ai.databinding.ActivityMainBinding
import com.ricedoctor.ai.model.UserProfile
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private val vm: ScanViewModel by viewModels()
    private val avatarPicker = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            try {
                vm.updateLocalAvatar(uri)
                Toast.makeText(this@MainActivity, "Đã cập nhật ảnh đại diện.", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Không thể cập nhật ảnh đại diện.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        AppCompatDelegate.setDefaultNightMode(SettingsRepository(this).theme)
        super.onCreate(savedInstanceState)
        val binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val dark = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, binding.root).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val nav = (supportFragmentManager.findFragmentById(R.id.content) as NavHostFragment).navController
        binding.bottomNavigation.setupWithNavController(nav)
        val main = setOf(R.id.scan, R.id.ranking, R.id.tools, R.id.history)
        val authScreens = setOf(R.id.onboarding, R.id.login)

        val settingsItem = binding.toolbar.menu.add(0, 1001, 0, "Cài đặt").apply {
            icon = AppCompatResources.getDrawable(this@MainActivity, R.drawable.ic_settings)?.mutate()?.apply {
                setTint(ContextCompat.getColor(this@MainActivity, R.color.primary))
            }
            setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }

        // Khung hiển thị avatar hồ sơ ở góc trên bên phải thanh tiêu đề
        val avatarSize = dp(34)
        val avatarView = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(avatarSize, avatarSize, Gravity.CENTER)
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Hồ sơ người dùng"
        }
        val avatarBox = FrameLayout(this).apply {
            val pad = dp(6)
            setPadding(pad, pad, dp(10), pad)
            addView(avatarView)
            setOnClickListener { showProfileSheet(nav) }
        }
        binding.toolbar.menu.add(0, 1002, 1, "Hồ sơ").apply {
            actionView = avatarBox
            setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }

        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == settingsItem.itemId && nav.currentDestination?.id != R.id.settings) {
                nav.navigate(R.id.settings)
                true
            } else {
                false
            }
        }

        fun updateAvatar(profile: UserProfile?) {
            if (profile?.photoUrl != null) {
                avatarView.clearColorFilter()
                avatarView.load(profile.photoUrl) {
                    transformations(CircleCropTransformation())
                    placeholder(R.drawable.ic_account)
                    error(R.drawable.ic_account)
                }
            } else {
                avatarView.setImageResource(R.drawable.ic_account)
                avatarView.setColorFilter(
                    ContextCompat.getColor(
                        this,
                        if (profile != null) R.color.primary else R.color.muted
                    )
                )
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.user.collect { profile -> updateAvatar(profile) }
            }
        }

        nav.addOnDestinationChangedListener { _, dest, _ ->
            binding.toolbar.title = if (dest.id == R.id.scan) "Rice Doctor AI" else dest.label
            binding.toolbar.logo = if (dest.id == R.id.scan) AppCompatResources.getDrawable(this, R.drawable.ic_leaf) else null
            binding.bottomNavigation.visibility = if (dest.id in main) View.VISIBLE else View.GONE
            binding.toolbar.visibility = if (dest.id in authScreens) View.GONE else View.VISIBLE
            binding.toolbar.navigationIcon = if (dest.id in main) null else AppCompatResources.getDrawable(this, R.drawable.ic_back)?.mutate()?.apply {
                setTint(ContextCompat.getColor(this@MainActivity, R.color.primary))
            }
            binding.toolbar.navigationContentDescription = "Quay lại"
            binding.toolbar.setNavigationOnClickListener { nav.navigateUp() }
        }

        if (savedInstanceState == null) {
            if (!SettingsRepository(this).onboarding) {
                nav.navigate(R.id.onboarding)
            } else if (vm.isSignedIn) {
                vm.refreshUserProfile()
                vm.syncCloudInBackground()
            }
        }
    }

    private fun showProfileSheet(nav: NavController) {
        val dialog = BottomSheetDialog(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(24))
        }
        val profile = vm.user.value

        val avatar = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Ảnh đại diện"
        }
        layout.addView(
            avatar,
            LinearLayout.LayoutParams(dp(72), dp(72)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            }
        )
        if (profile?.photoUrl != null) {
            avatar.load(profile.photoUrl) {
                transformations(CircleCropTransformation())
                placeholder(R.drawable.ic_account)
                error(R.drawable.ic_account)
            }
        } else {
            avatar.setImageResource(R.drawable.ic_account)
            avatar.setColorFilter(ContextCompat.getColor(this, if (profile != null) R.color.primary else R.color.muted))
        }

        fun addLine(value: String, size: Float = 15f, bold: Boolean = false, colorRes: Int = R.color.ink) {
            layout.addView(
                TextView(this).apply {
                    text = value
                    textSize = size
                    gravity = Gravity.CENTER_HORIZONTAL
                    setTextColor(ContextCompat.getColor(this@MainActivity, colorRes))
                    if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                },
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) }
            )
        }

        fun addButton(label: String, outlined: Boolean = false, onClick: () -> Unit) {
            val style = if (outlined) {
                com.google.android.material.R.attr.materialButtonOutlinedStyle
            } else {
                com.google.android.material.R.attr.materialButtonStyle
            }
            layout.addView(
                MaterialButton(this, null, style).apply {
                    text = label
                    isAllCaps = false
                    cornerRadius = dp(14)
                    minHeight = dp(48)
                    setOnClickListener { onClick() }
                },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            )
        }

        if (profile != null) {
            addLine(profile.displayName, 20f, true)
            if (profile.username.isNotBlank()) addLine("@${profile.username}", 14f, true, R.color.primary)
            if (profile.phone.isNotBlank()) addLine("SĐT: ${profile.phone}", 14f, false, R.color.muted)
            if (profile.email.isNotBlank()) addLine(profile.email, 14f, false, R.color.muted)
            addLine("Đăng nhập bằng ${profile.provider}", 13f, true, R.color.primary)
            val lastSync = vm.settings.lastSyncMs
            val syncText = if (lastSync > 0L) {
                val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("vi-VN"))
                "Đồng bộ Cloud gần nhất: ${fmt.format(Date(lastSync))}"
            } else {
                "Chưa đồng bộ Cloud lần nào."
            }
            addLine(syncText, 13f, false, R.color.muted)

            addButton("Cập nhật ảnh đại diện", true) {
                dialog.dismiss()
                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            addButton("Đặt / Đổi mật khẩu đăng nhập", true) {
                dialog.dismiss()
                showSetPasswordDialog()
            }
            addButton("Đồng bộ lịch sử với Cloud") {
                lifecycleScope.launch {
                    try {
                        val s = vm.syncCloudNow()
                        Toast.makeText(
                            this@MainActivity,
                            "Đồng bộ xong: tải lên ${s.uploaded}, tải về ${s.downloaded} bản ghi.",
                            Toast.LENGTH_LONG
                        ).show()
                        dialog.dismiss()
                    } catch (e: Exception) {
                        Toast.makeText(
                            this@MainActivity,
                            "Đồng bộ thất bại: ${e.localizedMessage ?: "Kiểm tra kết nối mạng."}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            addButton("Đăng xuất", true) {
                vm.signOut()
                Toast.makeText(this, "Đã đăng xuất. Chuyển về chế độ Khách.", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        } else {
            addLine("Chế độ Khách", 20f, true)
            addLine(
                "Bạn chưa đăng nhập. Dữ liệu lịch sử hiện chỉ lưu trên máy này và sẽ mất khi xóa ứng dụng.",
                14f,
                false,
                R.color.muted
            )
            addButton("Đăng nhập ngay") {
                dialog.dismiss()
                if (nav.currentDestination?.id != R.id.login) nav.navigate(R.id.login)
            }
        }
        addButton("Đóng", true) { dialog.dismiss() }
        dialog.setContentView(layout)
        dialog.show()
    }

    private fun showSetPasswordDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), 0)
        }
        val pwd = android.widget.EditText(this).apply {
            hint = "Mật khẩu mới (tối thiểu 6 ký tự)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val confirm = android.widget.EditText(this).apply {
            hint = "Nhập lại mật khẩu mới"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        box.addView(pwd)
        box.addView(confirm)
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Đặt / Đổi mật khẩu đăng nhập")
            .setMessage("Liên kết mật khẩu để đăng nhập song song bằng cả Google 1 chạm lẫn Gmail/Tên đăng nhập + Mật khẩu.")
            .setView(box)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu mật khẩu") { _, _ ->
                val p1 = pwd.text.toString()
                val p2 = confirm.text.toString()
                if (p1.length < 6) {
                    Toast.makeText(this, "Mật khẩu cần ít nhất 6 ký tự.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (p1 != p2) {
                    Toast.makeText(this, "Mật khẩu nhập lại chưa khớp.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                lifecycleScope.launch {
                    try {
                        vm.linkOrUpdatePassword(p1)
                        Toast.makeText(
                            this@MainActivity,
                            "Đã lưu mật khẩu! Bạn có thể đăng nhập bằng cả Google lẫn Mật khẩu.",
                            Toast.LENGTH_LONG
                        ).show()
                    } catch (e: Exception) {
                        Toast.makeText(
                            this@MainActivity,
                            e.localizedMessage ?: "Không thể cập nhật mật khẩu.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            .show()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()
}
