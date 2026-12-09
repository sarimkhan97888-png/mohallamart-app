package com.mohallamart.app.util

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.mohallamart.app.R

/** Chhota generic RecyclerView adapter (har list ke liye alag adapter nahi likhna). */
class SimpleAdapter<T, VB : ViewBinding>(
    private val inflater: (LayoutInflater, ViewGroup, Boolean) -> VB,
    private val binder: (VB, T, Int) -> Unit
) : RecyclerView.Adapter<SimpleAdapter.VH<VB>>() {

    var items: List<T> = emptyList()
        set(v) { field = v; notifyDataSetChanged() }

    class VH<VB : ViewBinding>(val b: VB) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH<VB> =
        VH(inflater(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH<VB>, position: Int) = binder(holder.b, items[position], position)
    override fun getItemCount() = items.size
}

/** Category chips ("Sabhi" + preset list). onSelect(null) = sabhi. */
fun ChipGroup.setupCategories(onSelect: (String?) -> Unit) {
    removeAllViews()
    isSingleSelection = true
    isSelectionRequired = true
    val checked = intArrayOf(android.R.attr.state_checked)
    val none = intArrayOf()
    listOf<String?>(null).plus(Categories.all).forEachIndexed { i, code ->
        val chip = Chip(context).apply {
            id = View.generateViewId()
            text = if (code == null) tr("All", "सभी") else Categories.label(code)
            tag = code
            isCheckable = true
            isCheckedIconVisible = false
            isChecked = i == 0
            chipBackgroundColor = ColorStateList(arrayOf(checked, none),
                intArrayOf(context.getColor(R.color.mm_primary), Color.WHITE))
            setTextColor(ColorStateList(arrayOf(checked, none),
                intArrayOf(Color.WHITE, context.getColor(R.color.mm_text))))
        }
        addView(chip)
    }
    setOnCheckedStateChangeListener { group, ids ->
        val id = ids.firstOrNull() ?: return@setOnCheckedStateChangeListener
        onSelect(group.findViewById<Chip>(id).tag as String?)
    }
}
