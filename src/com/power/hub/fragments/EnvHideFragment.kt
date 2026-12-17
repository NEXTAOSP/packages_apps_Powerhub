/*
 * Copyright (C) 2026 NEXTAOSP
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.power.hub.fragments

import android.app.ActivityManager
import android.app.AlertDialog
import android.os.Bundle
import android.os.UserManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.NonNull
import androidx.annotation.Nullable
import androidx.fragment.app.Fragment
import com.android.internal.util.HideDeveloperStatusUtils
import com.android.settings.R

class EnvHideFragment : Fragment() {

    private lateinit var activityManager: ActivityManager
    private lateinit var userInfos: List<android.content.pm.UserInfo>
    private val hideDevUtils = HideDeveloperStatusUtils()

    private lateinit var statusPill: TextView
    private lateinit var envHideContainer: LinearLayout
    private lateinit var envHideEmpty: TextView
    private lateinit var addEnvHideRow: View
    private lateinit var hideDevContainer: LinearLayout
    private lateinit var hideDevEmpty: TextView
    private lateinit var addHideDevRow: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activityManager = requireContext().getSystemService(ActivityManager::class.java)
            as ActivityManager
        userInfos = UserManager.get(requireContext()).users
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.fragment_spoof_env_hide, container, false)

    override fun onViewCreated(@NonNull view: View, @Nullable savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        statusPill = view.findViewById(R.id.env_hide_status_pill)
        envHideContainer = view.findViewById(R.id.env_hide_apps_container)
        envHideEmpty = view.findViewById(R.id.env_hide_apps_empty)
        addEnvHideRow = view.findViewById(R.id.row_add_env_hide)
        hideDevContainer = view.findViewById(R.id.hide_dev_apps_container)
        hideDevEmpty = view.findViewById(R.id.hide_dev_apps_empty)
        addHideDevRow = view.findViewById(R.id.row_add_hide_dev)

        addEnvHideRow.setOnClickListener { showEnvHidePicker() }
        addHideDevRow.setOnClickListener { showHideDevPicker() }

        childFragmentManager.setFragmentResultListener(
            REQ_PICK_ENV_HIDE,
            viewLifecycleOwner,
        ) { _, result ->
            val selection = result.getStringArrayList(SpoofAppPickerSheet.RESULT_SELECTION)
            if (selection != null) {
                applyEnvHideSelection(selection)
            }
        }

        childFragmentManager.setFragmentResultListener(
            REQ_PICK_HIDE_DEV,
            viewLifecycleOwner,
        ) { _, result ->
            val selection = result.getStringArrayList(SpoofAppPickerSheet.RESULT_SELECTION)
            if (selection != null) {
                applyHideDevSelection(selection)
            }
        }

        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun loadEnvHideMasks(): LinkedHashMap<String, Int> {
        val map = LinkedHashMap<String, Int>()
        val raw = Settings.Secure.getString(
            requireContext().contentResolver,
            Settings.Secure.NEXT_ENV_HIDE_APP_MASKS,
        ) ?: return map
        for (token in raw.split(",")) {
            val eq = token.indexOf('=')
            if (eq <= 0 || eq >= token.length - 1) continue
            val pkg = token.substring(0, eq).trim()
            val mask = token.substring(eq + 1).trim().toIntOrNull()?.and(MASK_ALL) ?: 0
            if (pkg.isNotEmpty() && mask != 0) {
                map[pkg] = mask
            }
        }
        return map
    }

    private fun saveEnvHideMasks(map: Map<String, Int>) {
        val serialized = map.entries
            .filter { it.key.isNotBlank() && (it.value and MASK_ALL) != 0 }
            .joinToString(",") { "${it.key}=${it.value and MASK_ALL}" }
        for (info in userInfos) {
            Settings.Secure.putStringForUser(
                requireContext().contentResolver,
                Settings.Secure.NEXT_ENV_HIDE_APP_MASKS,
                serialized,
                info.id,
            )
        }
    }

    private fun getHideDevPackages(): List<String> {
        return HideDeveloperStatusUtils.getApps(requireContext())
            .filter { it.isNotBlank() }
            .sorted()
    }

    private fun refresh() {
        if (!isAdded) return
        val masks = loadEnvHideMasks()
        val hideDevApps = getHideDevPackages()
        val totalConfigured = masks.size + hideDevApps.size

        SpoofUi.bindStatusPill(
            statusPill,
            if (totalConfigured == 0) {
                getString(R.string.spoof_env_hide_status_default)
            } else {
                getString(R.string.spoof_env_hide_status_active, masks.size, hideDevApps.size)
            },
            if (totalConfigured == 0) SpoofUi.TONE_MUTED else SpoofUi.TONE_ACCENT,
        )

        SpoofUi.bindActionRow(
            addEnvHideRow,
            R.drawable.ic_powerhub_spoofing_expressive,
            getString(R.string.spoof_choose_apps),
            getString(R.string.spoof_env_hide_bionic_action_summary),
        )
        SpoofUi.bindActionRow(
            addHideDevRow,
            R.drawable.ic_blacklist,
            getString(R.string.spoof_choose_apps),
            getString(R.string.spoof_hide_dev_action_summary),
        )

        envHideContainer.removeAllViews()
        envHideEmpty.visibility = if (masks.isEmpty()) View.VISIBLE else View.GONE
        for ((pkg, mask) in masks) {
            val row = LayoutInflater.from(envHideContainer.context)
                .inflate(R.layout.row_spoof_choice, envHideContainer, false)
            val icon = row.findViewById<ImageView>(R.id.row_icon)
            val title = row.findViewById<TextView>(R.id.row_title)
            val summary = row.findViewById<TextView>(R.id.row_summary)
            val delete = row.findViewById<ImageView>(R.id.row_delete)
            val chevron = row.findViewById<ImageView>(R.id.row_chevron)

            icon.setImageDrawable(SpoofUi.loadAppIcon(requireContext(), pkg))
            icon.imageTintList = null
            icon.visibility = View.VISIBLE
            title.text = SpoofUi.appLabel(requireContext(), pkg)
            summary.text = formatMaskSummary(mask)
            chevron.visibility = View.VISIBLE
            delete.visibility = View.VISIBLE
            row.setOnClickListener { showBitmaskDialog(pkg, mask) }
            delete.setOnClickListener {
                val updated = loadEnvHideMasks()
                updated.remove(pkg)
                saveEnvHideMasks(updated)
                refresh()
            }
            envHideContainer.addView(row)
        }

        hideDevContainer.removeAllViews()
        hideDevEmpty.visibility = if (hideDevApps.isEmpty()) View.VISIBLE else View.GONE
        for (pkg in hideDevApps) {
            val row = LayoutInflater.from(hideDevContainer.context)
                .inflate(R.layout.row_spoof_choice, hideDevContainer, false)
            val icon = row.findViewById<ImageView>(R.id.row_icon)
            val title = row.findViewById<TextView>(R.id.row_title)
            val summary = row.findViewById<TextView>(R.id.row_summary)
            val delete = row.findViewById<ImageView>(R.id.row_delete)
            row.findViewById<ImageView>(R.id.row_chevron).visibility = View.GONE

            icon.setImageDrawable(SpoofUi.loadAppIcon(requireContext(), pkg))
            icon.imageTintList = null
            icon.visibility = View.VISIBLE
            title.text = SpoofUi.appLabel(requireContext(), pkg)
            summary.text = pkg
            delete.visibility = View.VISIBLE
            delete.setOnClickListener {
                setHideDev(pkg, false)
                refresh()
            }
            hideDevContainer.addView(row)
        }
    }

    private fun formatMaskSummary(mask: Int): String {
        val parts = ArrayList<String>()
        if ((mask and MASK_CMDLINE) != 0) parts.add("cmdline")
        if ((mask and MASK_SELINUX_VINTF) != 0) parts.add("sepolicy/vintf")
        if ((mask and MASK_RRO_MAPS) != 0) parts.add("maps")
        if ((mask and MASK_PATHS) != 0) parts.add("paths")
        if ((mask and MASK_PROPS) != 0) parts.add("props")
        if ((mask and MASK_MOUNTS_STATFS) != 0) parts.add("mounts/statfs")
        return parts.joinToString(" · ")
    }

    private fun showBitmaskDialog(pkg: String, currentMask: Int) {
        val labels = arrayOf(
            getString(R.string.spoof_env_hide_bit_cmdline),
            getString(R.string.spoof_env_hide_bit_selinux_vintf),
            getString(R.string.spoof_env_hide_bit_rro_maps),
            getString(R.string.spoof_env_hide_bit_paths),
            getString(R.string.spoof_env_hide_bit_props),
            getString(R.string.spoof_env_hide_bit_mounts_statfs),
        )
        val bits = intArrayOf(
            MASK_CMDLINE,
            MASK_SELINUX_VINTF,
            MASK_RRO_MAPS,
            MASK_PATHS,
            MASK_PROPS,
            MASK_MOUNTS_STATFS,
        )
        val checked = BooleanArray(bits.size) { i -> (currentMask and bits[i]) != 0 }

        AlertDialog.Builder(requireContext())
            .setTitle(SpoofUi.appLabel(requireContext(), pkg))
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                var newMask = 0
                for (i in bits.indices) {
                    if (checked[i]) newMask = newMask or bits[i]
                }
                val updated = loadEnvHideMasks()
                if (newMask == 0) {
                    updated.remove(pkg)
                } else {
                    updated[pkg] = newMask
                }
                saveEnvHideMasks(updated)
                refresh()
            }
            .setNeutralButton(R.string.spoof_env_hide_preset_safe) { _, _ ->
                val updated = loadEnvHideMasks()
                updated[pkg] = MASK_SAFE_PRESET
                saveEnvHideMasks(updated)
                refresh()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showEnvHidePicker() {
        val current = ArrayList(loadEnvHideMasks().keys)
        SpoofAppPickerSheet.newInstance(
            REQ_PICK_ENV_HIDE,
            getString(R.string.spoof_env_hide_bionic_section),
            SpoofAppAdapter.MODE_MULTI,
            current,
            ArrayList(listOf(requireContext().packageName)),
            false,
            true,
            false,
        ).show(childFragmentManager, "env_hide_picker")
    }

    private fun applyEnvHideSelection(selection: List<String>) {
        val selected = selection.toSet()
        val updated = loadEnvHideMasks()
        updated.keys.retainAll(selected)
        for (pkg in selected) {
            if (!updated.containsKey(pkg)) {
                updated[pkg] = MASK_SAFE_PRESET
            }
        }
        saveEnvHideMasks(updated)
        refresh()
    }

    private fun showHideDevPicker() {
        val current = ArrayList(getHideDevPackages())
        SpoofAppPickerSheet.newInstance(
            REQ_PICK_HIDE_DEV,
            getString(R.string.spoof_hide_dev_section),
            SpoofAppAdapter.MODE_MULTI,
            current,
            ArrayList(listOf(requireContext().packageName)),
            false,
            true,
            false,
        ).show(childFragmentManager, "hide_dev_picker")
    }

    private fun applyHideDevSelection(selection: List<String>) {
        val selected = selection.toSet()
        val current = getHideDevPackages()
        for (pkg in selected) {
            if (!current.contains(pkg)) setHideDev(pkg, true)
        }
        for (pkg in current) {
            if (!selected.contains(pkg)) setHideDev(pkg, false)
        }
        refresh()
    }

    private fun setHideDev(pkg: String, hidden: Boolean) {
        if (pkg.isBlank()) return
        for (info in userInfos) {
            if (hidden) {
                hideDevUtils.addApp(requireContext(), pkg, info.id)
            } else {
                hideDevUtils.removeApp(requireContext(), pkg, info.id)
            }
        }
        try {
            activityManager.forceStopPackage(pkg)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val REQ_PICK_ENV_HIDE = "spoof:env_hide_pick"
        private const val REQ_PICK_HIDE_DEV = "spoof:hide_dev_pick"

        const val MASK_CMDLINE = 1 shl 0
        const val MASK_SELINUX_VINTF = 1 shl 1
        const val MASK_RRO_MAPS = 1 shl 2
        const val MASK_PATHS = 1 shl 3
        const val MASK_PROPS = 1 shl 4
        const val MASK_MOUNTS_STATFS = 1 shl 5
        const val MASK_SAFE_PRESET =
            MASK_CMDLINE or MASK_SELINUX_VINTF or MASK_RRO_MAPS or MASK_PATHS or MASK_PROPS
        const val MASK_ALL = MASK_SAFE_PRESET or MASK_MOUNTS_STATFS
    }
}
