package com.ricedoctor.ai.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import coil.load
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.ricedoctor.ai.R
import com.ricedoctor.ai.databinding.FragmentPageBinding
import com.ricedoctor.ai.model.DiseaseInfo
import java.text.SimpleDateFormat
import java.util.*

abstract class PageFragment : Fragment() {
    protected val vm: ScanViewModel by activityViewModels()
    private var binding: FragmentPageBinding? = null
    protected val body get() = requireNotNull(binding).body
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        binding = FragmentPageBinding.inflate(inflater, container, false)
        return requireNotNull(binding).root
    }
    override fun onViewCreated(view: View, state: Bundle?) { render() }
    override fun onDestroyView() { binding = null; super.onDestroyView() }
    abstract fun render()
    protected fun dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()
    protected fun color(@ColorRes id: Int) = ContextCompat.getColor(requireContext(), id)
    protected fun text(parent: LinearLayout, value: String, size: Float = 15f, bold: Boolean = false, tint: Int = color(R.color.ink)): TextView =
        TextView(requireContext()).apply {
            text = value; textSize = size; setTextColor(tint)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setLineSpacing(dp(3).toFloat(), 1f)
            parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
    protected fun heading(title: String, subtitle: String = "") {
        text(body, title, 27f, true)
        if (subtitle.isNotEmpty()) text(body, subtitle, 15f, tint = color(R.color.muted))
    }
    protected fun card(parent: LinearLayout = body, padding: Int = 16): LinearLayout {
        val card = MaterialCardView(requireContext()).apply {
            radius = dp(20).toFloat(); cardElevation = 0f; strokeWidth = dp(1); strokeColor = color(R.color.border)
            setCardBackgroundColor(color(R.color.surface))
        }
        val inner = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(padding),dp(padding),dp(padding),dp(padding))
        }
        card.addView(inner)
        parent.addView(card, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(14) })
        return inner
    }
    protected fun button(parent: LinearLayout, label: String, outlined: Boolean = false, action: () -> Unit): MaterialButton =
        MaterialButton(requireContext(), null, if (outlined) com.google.android.material.R.attr.materialButtonOutlinedStyle else com.google.android.material.R.attr.materialButtonStyle).apply {
            text = label; textSize = 14f; cornerRadius = dp(15); minHeight = dp(48); isAllCaps = false
            setOnClickListener { action() }
            parent.addView(this, LinearLayout.LayoutParams(-1,-2).apply { topMargin = dp(4); bottomMargin = dp(4) })
        }
    protected fun row(parent: LinearLayout): LinearLayout = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.HORIZONTAL
        parent.addView(this, LinearLayout.LayoutParams(-1,-2))
    }
    protected fun column(parent: LinearLayout): LinearLayout = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        parent.addView(this, LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd = dp(5) })
    }
    protected fun input(parent: LinearLayout, hint: String, value: String = "", numeric: Boolean = false): EditText =
        EditText(requireContext()).apply {
            this.hint = hint; setText(value); textSize = 15f
            if(numeric) inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            parent.addView(this, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(8) })
        }
    protected fun spinner(parent: LinearLayout, choices: List<String>, selected: String = choices.first()): Spinner =
        Spinner(requireContext()).apply {
            adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, choices)
            setSelection(choices.indexOf(selected).coerceAtLeast(0)); minimumHeight = dp(48)
            parent.addView(this, LinearLayout.LayoutParams(-1,-2))
        }
    protected fun notice(message: String) { Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show() }
    protected fun confirm(title: String, message: String, action: () -> Unit) {
        MaterialAlertDialogBuilder(requireContext()).setTitle(title).setMessage(message).setNegativeButton("Hủy", null).setPositiveButton("Xác nhận") { _, _ -> action() }.show()
    }
    protected fun requireLogin(featureName: String, onAllowed: () -> Unit) {
        if (vm.isSignedIn) {
            onAllowed()
        } else {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Yêu cầu đăng nhập")
                .setMessage("Vui lòng đăng nhập để sử dụng tính năng $featureName.")
                .setNegativeButton("Đóng", null)
                .setPositiveButton("Đăng nhập") { _, _ -> navigate(R.id.login) }
                .show()
        }
    }
    protected fun navigate(id: Int) { if(findNavController().currentDestination?.id != id) findNavController().navigate(id) }
    protected fun home() { if (!findNavController().popBackStack(R.id.scan, false)) navigate(R.id.scan) }
    protected fun percent(value: Float) = String.format(Locale.forLanguageTag("vi-VN"), "%.2f%%", value * 100)
    protected fun date(ms: Long) = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("vi-VN")).format(Date(ms))
    protected fun section(parent: LinearLayout, label: String, items: List<String>) {
        text(parent, label, 17f, true)
        items.forEach { text(parent, "•  " + it) }
    }
    protected fun showDisease(disease: DiseaseInfo) {
        val dialog = BottomSheetDialog(requireContext())
        val scroll = ScrollView(requireContext())
        val layout = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22),dp(24),dp(22),dp(24)) }
        scroll.addView(layout)
        text(layout,disease.vietnameseName,25f,true)
        text(layout,disease.englishName + "  ·  " + disease.causeType,14f,tint=color(R.color.muted))
        text(layout,disease.scientificName)
        disease.imageAsset?.let { asset ->
            val photo=ImageView(requireContext()).apply {
                load("file:///android_asset/"+asset); scaleType=ImageView.ScaleType.FIT_CENTER
                contentDescription="Ảnh minh họa "+disease.vietnameseName
            }
            layout.addView(photo,LinearLayout.LayoutParams(-1,dp(170)))
            val credit = if (asset.contains("dsc_")) "Ảnh: Shah, Prajapati & Dabhi (2017), UCI · CC BY 4.0" else "Ảnh mẫu: Rice Disease Dataset (Kaggle / Project-AgML)"
            text(layout,credit,12f,tint=color(R.color.muted))
        }
        text(layout,disease.description)
        text(layout,"Lây lan: " + disease.spreadLevelLabel + (disease.spreadRank?.let { " • Hạng " + it + "/5" } ?: ""))
        text(layout,"Nguy hại: " + disease.severityLevel)
        section(layout,"Triệu chứng",disease.symptoms)
        section(layout,"Điều kiện xuất hiện",disease.favorableConditions)
        section(layout,"Ảnh hưởng",disease.diseaseEffects)
        treatments(layout,disease)
        text(layout,"Lưu ý sinh trưởng",17f,true); text(layout,disease.growthStageTips)
        section(layout,"Nguồn tham khảo",disease.referenceSources)
        text(layout,disease.disclaimer,13f,tint=color(R.color.muted))
        button(layout,"Quét bệnh") { dialog.dismiss(); home() }
        button(layout,"Đóng",true) { dialog.dismiss() }
        dialog.setContentView(scroll)
        dialog.show()
    }
    protected fun treatments(parent: LinearLayout, disease: DiseaseInfo) {
        val tabs = com.google.android.material.tabs.TabLayout(requireContext())
        tabs.addTab(tabs.newTab().setText("Canh tác")); tabs.addTab(tabs.newTab().setText("Hoạt chất"))
        parent.addView(tabs)
        val contents = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL; setPadding(0,dp(12),0,0) }
        parent.addView(contents)
        fun update(index: Int) {
            contents.removeAllViews()
            if(index == 0) { section(contents,"Biện pháp canh tác",disease.cultivationMeasures); section(contents,"Phòng ngừa",disease.preventionTips) }
            else section(contents,"Nhóm hoạt chất tham khảo",disease.recommendedTreatments)
        }
        tabs.addOnTabSelectedListener(object : com.google.android.material.tabs.TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: com.google.android.material.tabs.TabLayout.Tab) = update(tab.position)
            override fun onTabUnselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
            override fun onTabReselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
        })
        update(0)
    }
}
